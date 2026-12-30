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

    /** The site's own icon, once it has been fetched. */
    fun logo(source: String): Bitmap? = BitmapFactory.decodeFile(logoFile(source).path)

    private fun logoFile(source: String) = File(context.filesDir, "feed-${source.hashCode()}.png")

    /** Asked for where the stories point, since a feed often lives on a host of its own. Slow. */
    private fun keepLogo(
        source: String,
        stories: List<Story>,
    ) {
        if (logoFile(source).exists()) return
        val host = stories.firstOrNull()?.let { runCatching { URL(it.link).host }.getOrNull() } ?: return
        val picture =
            LOGOS.firstNotNullOfOrNull { path ->
                fetchBytes("https://$host/$path")?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            } ?: return
        logoFile(source).outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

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
            keepLogo(found, stories)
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
    fun refresh(onNew: () -> Unit) {
        val now = System.currentTimeMillis()
        val old = sources.filter { now - kept.getLong(AT + it, 0) > FRESH_MILLIS }
        if (old.isEmpty()) return
        // Marked first, so that a redraw while they are on the way asks nothing twice.
        old.forEach { kept.edit().putLong(AT + it, now).apply() }
        thread {
            old.forEach { source ->
                val stories = fetch(source)?.let(::parse).orEmpty()
                if (stories.isNotEmpty()) {
                    keepLogo(source, stories)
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
            val bytes = link?.inputStream?.use { it.readBytes() }
            // Feeds and icons are small; anything far larger is something else.
            bytes?.takeIf { it.size <= LARGEST }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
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

    private fun parse(text: String): List<Story> {
        val stories = ArrayList<Story>()
        try {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(text.reader())
            var source = ""
            var title = ""
            var link = ""
            var time = 0L
            var inside = false
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.END_TAG && parser.name in ENTRIES) {
                    inside = false
                    if (title.isNotEmpty() && link.startsWith("http")) {
                        stories.add(Story(title, link, source, time))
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
                            if (inside) link = words
                        } else if (inside && (kind == null || kind == "alternate")) {
                            link = href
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
        const val AT = "at "
        val LOGOS = listOf("apple-touch-icon.png", "favicon.ico")
        const val PER_FEED = 20
        const val HEAD = 100
        const val LARGEST = 3_000_000
        const val TIMEOUT_MILLIS = 8000
        const val FRESH_MILLIS = 15 * 60 * 1000L
    }
}
