package app.dawnly.ui.news

import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import app.dawnly.R
import app.dawnly.data.CardStore
import app.dawnly.data.Feeds
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.CardViews
import app.dawnly.ui.Style
import app.dawnly.ui.open
import app.dawnly.ui.redraw
import app.dawnly.ui.setPullableContent
import app.dawnly.ui.showSheet
import app.dawnly.ui.showWallpaperIfChosen

/**
 * The page left of the home screen: stories from the feeds the owner added, and what chosen news apps
 * have sent as notifications, the newest first.
 */
class NewsActivity : Activity() {
    private val style by lazy { Style(this) }
    private val user by lazy { UserStore(this) }
    private val cards by lazy { CardViews(this, style, ::show) }
    private val feeds by lazy { Feeds(this) }

    override fun onResume() {
        super.onResume()
        DawnlyListener.onChange = ::show
        show()
        feeds.refresh(::show)
    }

    override fun onPause() {
        DawnlyListener.onChange = null
        cards.hideAgain()
        super.onPause()
    }

    /** Kept across redraws, so that a new headline does not throw the reader back to the top. */
    private var screen: ScrollView? = null

    private fun show() {
        val read = screen?.scrollY ?: 0
        val top = style.row()
        val title = style.text(getString(R.string.news), Style.Text.DISPLAY, Style.Weight.STRONG)
        top.addView(title, style.filling())
        val choose = style.iconButton(R.drawable.ic_settings, getString(R.string.news_sources))
        choose.setOnClickListener { chooseSources() }
        top.addView(choose, LinearLayout.LayoutParams(style.dp(48), style.dp(48)))

        val list = style.column()
        list.setPadding(style.dp(16), style.dp(12), style.dp(16), style.dp(24))
        list.addView(top)
        val chosen = user.newsApps
        val sent = CardStore(this).load().filter { it.packageName in chosen }.map { it.time to cards.view(it) }
        val logos = feeds.sources.associateWith(feeds::logo)
        val fed = feeds.sources.flatMap { source -> feeds.stories(source).map { it.time to story(it, logos[source]) } }
        val news = (sent + fed).sortedByDescending { it.first }
        if (chosen.isEmpty() && feeds.sources.isEmpty()) {
            val add =
                style.button(getString(R.string.news_sources), drawable = R.drawable.ic_add) { chooseSources() }
            list.addView(add, style.below(24))
        }
        if (news.isEmpty()) {
            val none = style.text(getString(R.string.news_empty), Style.Text.BODY, tint = style.muted)
            list.addView(none, style.below(16))
        }
        news.forEach { list.addView(it.second, style.below(8)) }

        val page =
            ScrollView(this).apply {
                addView(list)
                background = style.backdrop()
                setOnScrollChangeListener { _, _, _, _, _ -> list.redraw() }
                setOnApplyWindowInsetsListener { view, insets ->
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    view.setPadding(0, bars.top, 0, bars.bottom)
                    insets
                }
            }
        screen = page
        setPullableContent(page)
        page.post { page.scrollTo(0, read) }
        showWallpaperIfChosen()
    }

    private fun story(
        story: Feeds.Story,
        logo: Bitmap?,
    ): View {
        val card = style.column()
        card.background = style.glass(CARD_RADIUS)
        card.setPadding(style.dp(18), style.dp(14), style.dp(18), style.dp(14))
        val ago = if (story.time == 0L) "" else "  ·  " + DateUtils.getRelativeTimeSpanString(story.time)
        val from = style.row()
        from.addView(badge(story.source, logo), LinearLayout.LayoutParams(style.dp(LOGO_DP), style.dp(LOGO_DP)))
        val named = style.text(story.source + ago, Style.Text.CAPTION, tint = style.muted, maxLines = 1)
        from.addView(named, style.after(8))
        card.addView(from)
        card.addView(style.text(story.title, Style.Text.BODY, Style.Weight.STRONG, maxLines = 3), style.below(8))
        card.isClickable = true
        card.isFocusable = true
        card.setOnClickListener {
            val read = Intent(Intent.ACTION_VIEW, Uri.parse(story.link))
            if (!open(read)) Toast.makeText(this, R.string.app_refused, Toast.LENGTH_LONG).show()
        }
        return card
    }

    /** The site's icon, or its first letter until there is one. */
    private fun badge(
        name: String,
        logo: Bitmap?,
    ): View =
        if (logo == null) {
            style.text(name.take(1).uppercase(), Style.Text.CAPTION, Style.Weight.STRONG).apply {
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                background = style.glass(LOGO_DP / 2)
            }
        } else {
            ImageView(this).apply {
                setImageBitmap(logo)
                background = style.glass(LOGO_DP / 4)
                clipToOutline = true
            }
        }

    /** Feeds added by address or from a short list, and news apps. */
    private fun chooseSources(): Unit =
        showSheet(style, getString(R.string.news_sources)) { body, close ->
            feeds.sources.sorted().forEach { source ->
                val name =
                    feeds.stories(source).firstOrNull()?.source
                        ?: source.substringAfter("://").removePrefix("www.").trimEnd('/')
                val remove =
                    style.chip(
                        name,
                        R.drawable.ic_close,
                        false,
                        feeds.logo(source)?.let { BitmapDrawable(resources, it) },
                    ) {
                        feeds.remove(source)
                        close()
                        show()
                        chooseSources()
                    }
                val mark = remove.compoundDrawablesRelative[0]
                val cross = style.icon(R.drawable.ic_close, style.muted, 17)
                remove.setCompoundDrawablesRelative(mark, null, cross, null)
                remove.compoundDrawablePadding = style.dp(8)
                remove.contentDescription = "${getString(R.string.delete)} $name"
                body.addView(style.flow().apply { addView(remove) }, style.below(8))
            }

            fun add(address: String) {
                close()
                feeds.add(address) { found ->
                    if (!found) Toast.makeText(this, R.string.feed_failed, Toast.LENGTH_LONG).show()
                    if (!isDestroyed) show()
                }
            }
            val field = style.field(getString(R.string.feed_address), maxLines = 1)
            body.addView(field, style.below(12))
            val save = getString(R.string.feed_add)
            body.addView(style.button(save, drawable = R.drawable.ic_add) { add("${field.text}") }, style.below(8))
            val flow = style.flow()
            val offered = suggestions().filter { it.second !in feeds.sources }
            val chips =
                offered.associate { (name, address) ->
                    val icon = feeds.logo(address)?.let { BitmapDrawable(resources, it) }
                    val chip = style.chip(name, R.drawable.ic_add, false, icon) { add(address) }
                    flow.addView(chip)
                    address to chip
                }
            val sites = offered.associate { it.second to it.third }
            feeds.fetchLogos(sites) { address, icon ->
                val mark =
                    BitmapDrawable(
                        resources,
                        icon,
                    ).apply { setBounds(0, 0, style.dp(MARK_DP), style.dp(MARK_DP)) }
                chips[address]?.setCompoundDrawablesRelative(mark, null, null, null)
            }
            body.addView(flow, style.below(8))
            val fromApps =
                style.link(getString(R.string.news_choose)) {
                    close()
                    chooseApps()
                }
            body.addView(fromApps, style.below(12))
        }

    private fun suggestions() =
        if (resources.configuration.locales[0].language == "tr") {
            listOf(
                Triple("BBC Türkçe", "https://feeds.bbci.co.uk/turkce/rss.xml", "https://www.bbc.com/turkce"),
                Triple("NTV", "https://www.ntv.com.tr/gundem.rss", "https://www.ntv.com.tr"),
                Triple("Anadolu Ajansı", "https://www.aa.com.tr/tr/rss/default?cat=guncel", "https://www.aa.com.tr/tr"),
                Triple("Webtekno", "https://www.webtekno.com/rss.xml", "https://www.webtekno.com"),
            )
        } else {
            listOf(
                Triple("BBC News", "https://feeds.bbci.co.uk/news/rss.xml", "https://www.bbc.com/news"),
                Triple("The Verge", "https://www.theverge.com/rss/index.xml", "https://www.theverge.com"),
                Triple("Hacker News", "https://hnrss.org/frontpage", "https://news.ycombinator.com"),
            )
        }

    /** Every app on the phone, those that call themselves news apps first. */
    private fun chooseApps() =
        showSheet(style, getString(R.string.news_choose)) { body, _ ->
            val pane = style.pane()
            getSystemService(LauncherApps::class.java)
                .getActivityList(null, Process.myUserHandle())
                .distinctBy { it.applicationInfo.packageName }
                .filter { it.applicationInfo.packageName != packageName }
                .map { it to it.label.toString() }
                .sortedWith(
                    compareBy(
                        { it.first.applicationInfo.category != ApplicationInfo.CATEGORY_NEWS },
                        { it.second.lowercase() },
                    ),
                ).forEach { (app, name) ->
                    val id = app.applicationInfo.packageName
                    val row =
                        style.toggle(name, checked = id in user.newsApps, picture = app.getIcon(0)) { on ->
                            user.newsApps = if (on) user.newsApps + id else user.newsApps - id
                            show()
                        }
                    with(style) { pane.row(row) }
                }
            body.addView(pane, style.below(12))
        }

    private companion object {
        const val CARD_RADIUS = 26
        const val LOGO_DP = 24
        const val MARK_DP = 22
    }
}
