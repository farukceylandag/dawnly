package app.dawnly.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** Headlines from the news feeds (RSS or Atom) the owner added, kept for reading without a network. */
class Feeds(
    private val context: Context,
) {
    data class Story(
        val title: String,
        val link: String,
        val source: String,
        val time: Long,
    )

    private val kept = context.getSharedPreferences("news", Context.MODE_PRIVATE)
    private val user = UserStore(context)

    val sources get() = user.feeds

    fun stories(source: String): List<Story> = read(source)

    /** What was swiped away from the news page: links of stories and keys of cards. */
    val gone: Set<String> get() = kept.getStringSet(GONE, emptySet()).orEmpty()

    fun dismiss(id: String) {
        val before =
            gone.takeIf { it.size < MOST_GONE } ?: run {
                // Keep what could still come back: stories the feeds still carry and cards still kept.
                val links = sources.flatMapTo(HashSet()) { source -> stories(source).map { it.link } }
                val cards = CardStore(context).load().mapTo(HashSet()) { "${it.key} ${it.time}" }
                gone.filter { it in links || it in cards }.toSet()
            }
        kept.edit().putStringSet(GONE, before + id).apply()
    }

    /** The site's own icon, once it has been fetched. */
    fun logo(source: String): Bitmap? = BitmapFactory.decodeFile(logoFile(source).path)

    private fun logoFile(source: String) = File(context.filesDir, "mark-${source.hashCode()}.png")

    /** Icons for feeds not added yet, so that the list to choose from can show them. */
    fun fetchLogos(
        sites: Map<String, String>,
        onNew: (String, Bitmap) -> Unit,
    ) {
        thread {
            sites.filterKeys { !logoFile(it).exists() }.forEach { (source, site) ->
                keepLogo(source, site)
                logo(source)?.let { context.mainExecutor.execute { onNew(source, it) } }
            }
        }
    }

    /**
     * The icon a page of the site names for itself, the largest first; the usual addresses only after
     * that, since some sites leave a blank picture there. Slow.
     */
    private fun keepLogo(
        source: String,
        page: String,
    ) {
        if (logoFile(source).exists()) return
        val base = runCatching { URL(page) }.getOrNull() ?: return
        val named = OWN[source]?.let(::listOf) ?: fetch(page)?.let { iconsNamedBy(it) }.orEmpty()
        val picture =
            (named + LOGOS).firstNotNullOfOrNull { path ->
                runCatching { URL(base, path).toString() }
                    .getOrNull()
                    ?.let(::fetchBytes)
                    ?.let(::picture)
                    ?.takeIf { it.width >= SMALLEST }
            } ?: return
        // Written aside first, so that a full disk leaves no half picture behind.
        val aside = File.createTempFile("icon", ".new", context.filesDir)
        try {
            aside.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            aside.renameTo(logoFile(source))
        } catch (_: IOException) {
            aside.delete()
        }
    }

    /** An icon scaled down as it is read: a small file can still name an enormous picture. */
    private fun picture(bytes: ByteArray): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        val most = maxOf(size.outWidth, size.outHeight)
        if (most <= 0) return null
        val options =
            BitmapFactory.Options().apply {
                inSampleSize =
                    Integer.highestOneBit(maxOf(most / WIDEST, 1)) * if (most > WIDEST) 2 else 1
            }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun iconsNamedBy(page: String): List<String> =
        Regex("""<link\b[^>]*>""", RegexOption.IGNORE_CASE)
            .findAll(page)
            .map { it.value }
            .filter { Regex("""rel=["'](apple-touch-icon|icon|shortcut icon)""").containsMatchIn(it) }
            .mapNotNull { tag ->
                val href = Regex("""href=["']([^"']+)""").find(tag)?.groupValues?.get(1) ?: return@mapNotNull null
                val size =
                    Regex("""sizes=["'](\d+)""")
                        .find(tag)
                        ?.groupValues
                        ?.get(1)
                        ?.toIntOrNull()
                // A touch icon that does not say its size is still a large one.
                val guess = if ("apple-touch-icon" in tag) TOUCH else 0
                (size ?: guess) to href.replace("&amp;", "&")
            }.filterNot { it.second.substringBefore('?').endsWith(".svg") }
            .sortedByDescending { it.first }
            .map { it.second }
            .take(TRIES)
            .toList()

    fun remove(source: String) {
        logoFile(source).delete()
        user.feeds = user.feeds - source
        kept.edit().remove(source).apply()
    }

    /**
     * Takes a feed's address, or a site's that names its feed. [done] hears on the main thread
     * whether one was found.
     */
    fun add(
        address: String,
        done: (Boolean) -> Unit,
    ) {
        val typed = address.trim()
        val url = if ("://" in typed) typed else "https://$typed"
        thread {
            var found = url
            var page = fetch(url)
            val named = page?.let { feedNamedBy(it, url) }
            if (named != null) {
                found = named
                page = fetch(named)
            }
            val stories = page?.let(::parse).orEmpty()
            if (stories.isNotEmpty()) keepLogo(found, siteOf(found, stories))
            context.mainExecutor.execute {
                if (stories.isNotEmpty()) {
                    user.feeds = user.feeds + found
                    keep(found, stories)
                }
                done(stories.isNotEmpty())
            }
        }
    }

    /** Asks again for what is older than a quarter of an hour; [onNew] runs on the main thread. */
    fun refresh(
        onNew: () -> Unit,
        atOnce: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        // A feed without its icon is asked again once, however fresh its stories are.
        val old =
            sources.filter {
                atOnce || now - kept.getLong(AT + it, 0) > FRESH_MILLIS || (!logoFile(it).exists() && sought.add(it))
            }
        if (old.isEmpty()) return
        // Marked first, so that a redraw while they are on the way asks nothing twice.
        old.forEach { kept.edit().putLong(AT + it, now).apply() }
        thread {
            old.forEach { source ->
                val stories = fetch(source)?.let(::parse).orEmpty()
                // Nothing came, perhaps without a network: ask again next time.
                if (stories.isEmpty()) kept.edit().remove(AT + source).apply()
                if (stories.isNotEmpty()) {
                    keepLogo(source, siteOf(source, stories))
                    context.mainExecutor.execute {
                        keep(source, stories)
                        onNew()
                    }
                }
            }
        }
    }

    private fun keep(
        source: String,
        stories: List<Story>,
    ) {
        val json = JSONArray()
        stories.take(PER_FEED).forEach {
            json.put(
                JSONObject()
                    .put("title", it.title)
                    .put("link", it.link)
                    .put("source", it.source)
                    .put("time", it.time),
            )
        }
        kept
            .edit()
            .putString(source, json.toString())
            .putLong(AT + source, System.currentTimeMillis())
            .apply()
    }

    private fun read(source: String): List<Story> =
        try {
            val json = JSONArray(kept.getString(source, "[]"))
            List(json.length()) {
                val one = json.getJSONObject(it)
                Story(one.getString("title"), one.getString("link"), one.getString("source"), one.getLong("time"))
            }
        } catch (_: JSONException) {
            emptyList()
        }

    private fun fetch(address: String): String? = fetchBytes(address)?.let(::decode)

    private fun fetchBytes(address: String): ByteArray? =
        try {
            val link = URL(address).openConnection() as? HttpURLConnection
            link?.connectTimeout = TIMEOUT_MILLIS
            link?.readTimeout = TIMEOUT_MILLIS
            link?.setRequestProperty("User-Agent", "Dawnly")
            val bytes = link?.inputStream?.use { it.readAtMost(LARGEST) }
            bytes
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            // A mistyped address or a refused request: either way there is nothing to show.
            null
        }

    private fun decode(bytes: ByteArray): String {
        val head = bytes.copyOf(minOf(bytes.size, HEAD)).decodeToString()
        val named = Regex("""encoding=["']([A-Za-z0-9_-]+)""").find(head)?.groupValues?.get(1)
        val charset = runCatching { charset(named ?: "UTF-8") }.getOrDefault(Charsets.UTF_8)
        return String(bytes, charset).trimStart('\uFEFF').trimStart()
    }

    private fun feedNamedBy(
        page: String,
        address: String,
    ): String? {
        val tag =
            Regex("""<link[^>]+application/(rss|atom)\+xml[^>]*>""", RegexOption.IGNORE_CASE).find(page)
                ?: return null
        val href = Regex("""href=["']([^"']+)""").find(tag.value)?.groupValues?.get(1) ?: return null
        return runCatching { URL(URL(address), href.replace("&amp;", "&")).toString() }.getOrNull()
    }

    /** The page each feed says it belongs to, by the feed's title. */
    private val sites = ConcurrentHashMap<String, String>()

    private fun siteOf(
        address: String,
        stories: List<Story>,
    ): String = stories.firstOrNull()?.let { sites[it.source] }?.takeIf { it.startsWith("http") } ?: address

    private fun parse(text: String): List<Story> {
        val stories = ArrayList<Story>()
        try {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(text.reader())
            var source = ""
            var site = ""
            var title = ""
            var link = ""
            var time = 0L
            var inside = false
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.END_TAG && parser.name in ENTRIES) {
                    inside = false
                    if (title.isNotEmpty() && (link.startsWith("https://") || link.startsWith("http://"))) {
                        stories.add(Story(title, link, source, time))
                        sites[source] = site
                    }
                }
                if (parser.eventType != XmlPullParser.START_TAG) continue
                when (parser.name) {
                    in ENTRIES -> {
                        inside = true
                        title = ""
                        link = ""
                        time = 0L
                    }

                    "title" -> {
                        val words = parser.nextText().trim()
                        if (inside) {
                            title = words
                        } else if (source.isEmpty()) {
                            source = words
                        }
                    }

                    "link" -> {
                        val href = parser.getAttributeValue(null, "href")
                        val kind = parser.getAttributeValue(null, "rel")
                        if (href == null) {
                            val words = parser.nextText().trim()
                            if (inside) {
                                link = words
                            } else if (site.isEmpty()) {
                                site = words
                            }
                        } else if (inside && (kind == null || kind == "alternate")) {
                            link = href
                        } else if (!inside && kind == "alternate" && site.isEmpty()) {
                            site = href
                        }
                    }

                    "pubDate", "published", "updated", "dc:date" -> {
                        val written = parser.nextText().trim()
                        if (inside && time == 0L) time = millis(written)
                    }
                }
            }
        } catch (_: XmlPullParserException) {
            // What was read before the fault is still good.
        } catch (_: IOException) {
            // A feed cut off in the middle is treated the same way.
        }
        return stories
    }

    private fun millis(written: String): Long {
        for (form in listOf(DateTimeFormatter.RFC_1123_DATE_TIME, DateTimeFormatter.ISO_OFFSET_DATE_TIME)) {
            try {
                return ZonedDateTime.parse(written, form).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                // The other form is tried next.
            }
        }
        return 0L
    }

    private companion object {
        val ENTRIES = setOf("item", "entry")
        const val GONE = "gone"
        const val MOST_GONE = 500
        const val AT = "seen "
        val sought = HashSet<String>()
        const val SMALLEST = 32

        // BBC News names a pattern of squares as its icon; its real one is only listed on other BBC pages.
        val OWN =
            mapOf(
                "https://feeds.bbci.co.uk/news/rss.xml" to
                    "https://static.files.bbci.co.uk/ws/simorgh-assets/public/news/images/icons/icon-192x192.png",
            )
        const val WIDEST = 256
        const val TOUCH = 180
        const val TRIES = 4
        val LOGOS = listOf("/apple-touch-icon.png", "/favicon.ico")
        const val PER_FEED = 20
        const val HEAD = 100
        const val LARGEST = 3_000_000
        const val TIMEOUT_MILLIS = 8000
        const val FRESH_MILLIS = 15 * 60 * 1000L
    }
}
