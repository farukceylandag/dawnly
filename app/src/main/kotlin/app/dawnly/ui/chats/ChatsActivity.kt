package app.dawnly.ui.chats

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.data.CardStore
import app.dawnly.data.HistoryStore
import app.dawnly.data.UserStore
import app.dawnly.ui.CardViews
import app.dawnly.ui.Style
import app.dawnly.ui.home.Pager
import app.dawnly.ui.open
import app.dawnly.ui.panel.PanelActivity
import app.dawnly.ui.redraw
import app.dawnly.ui.setPullableContent
import app.dawnly.ui.showSheet
import app.dawnly.ui.showWallpaperIfChosen

/** A page of cards for each assistant, side by side. What goes on a card is for the owner to pick. */
class ChatsActivity : Activity() {
    private val style by lazy { Style(this) }
    private val user by lazy { UserStore(this) }
    private val history by lazy { HistoryStore(this) }
    private val apps by lazy { AiApps(this) }
    private var page = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = savedInstanceState?.getInt(PAGE) ?: 0
    }

    override fun onResume() {
        super.onResume()
        show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PAGE, page)
    }

    private fun show() {
        val entries = history.load()
        val kept = entries.map { it.app }.distinct()
        val assistants = (apps.shown(apps.targets(false), user.chosenApps) + kept).distinct()
        page = page.coerceIn(0, maxOf(assistants.size - 1, 0))
        val top = style.row()
        val title = style.text(getString(R.string.chats), Style.Text.DISPLAY, Style.Weight.STRONG)
        top.addView(title, style.filling())
        val choose = style.iconButton(R.drawable.ic_settings, getString(R.string.on_cards))
        choose.setOnClickListener { chooseWhatShows() }
        top.addView(choose, LinearLayout.LayoutParams(style.dp(48), style.dp(48)))

        // One row however many apps there are: the one on screen has its name, the others only their mark.
        val names = style.row()
        lateinit var pager: Pager

        fun mark() {
            names.removeAllViews()
            assistants.forEachIndexed { at, app ->
                val picked = at == pager.current
                val name = if (picked) apps.name(app) else ""
                val chip = style.chip(name, 0, picked) { pager.show(at) }
                chip.setCompoundDrawablesRelative(logo(app, CHIP_LOGO), null, null, null)
                chip.compoundDrawablePadding = if (picked) style.dp(8) else 0
                chip.contentDescription = apps.name(app)
                names.addView(chip, style.after(if (at == 0) 0 else 6))
            }
        }
        var marked = -1
        pager =
            Pager(this) {
                if (marked != pager.current) {
                    marked = pager.current
                    page = marked
                    mark()
                }
                pager.pageAt(pager.current)?.redraw()
            }
        assistants.forEach { app -> pager.add(cardsOf(app, entries.filter { it.app == app })) }
        pager.show(page, smooth = false)

        val screen = style.column()
        screen.background = style.backdrop()
        val head = style.column()
        head.setPadding(style.dp(16), style.dp(12), style.dp(16), style.dp(8))
        head.addView(top)
        val row = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        row.addView(names)
        head.addView(row, style.below(8))
        screen.addView(head)
        screen.addView(pager, LinearLayout.LayoutParams(Style.MATCH, 0, 1f))
        screen.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            view.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
        setPullableContent(screen)
        showWallpaperIfChosen()
    }

    private fun cardsOf(
        app: String,
        entries: List<HistoryStore.Entry>,
    ): View {
        val hidden = user.hiddenOnCards
        val list = style.column()
        list.setPadding(style.dp(16), style.dp(4), style.dp(16), style.dp(24))
        val kept =
            entries.filter {
                val part = if (it.url.isEmpty()) ChatPart.SENT else ChatPart.LINKS
                part.name !in hidden
            }
        val sent =
            kept.map { entry ->
                val heading = if (entry.url.isEmpty()) R.string.you_sent else R.string.saved_link
                entry.time to
                    card(
                        app,
                        getString(heading),
                        entry.text,
                        entry.time,
                        { open(app, entry.url) },
                    ) { confirmRemove(entry) }
            }
        val replies =
            if (ChatPart.REPLIES.name in hidden) {
                emptyList()
            } else {
                val views = CardViews(this, style) {}
                CardStore(this).load().filter { it.packageName == app && user.shows(it) }.map {
                    val shown = CardViews.masked(it)
                    it.time to card(app, shown.title, shown.text, it.time, { views.openSource(it) })
                }
            }
        val cards = (sent + replies).sortedByDescending { it.first }
        // Sending to an app from the panel starts a conversation of its own there.
        val fresh =
            style.button(getString(R.string.new_chat), drawable = R.drawable.ic_add) {
                startActivity(Intent(this, PanelActivity::class.java).putExtra(PanelActivity.EXTRA_APP, app))
            }
        list.addView(fresh, style.below(4))
        if (cards.isEmpty()) {
            val none = style.text(getString(R.string.chats_empty), Style.Text.BODY, tint = style.muted)
            list.addView(none, style.below(24))
        }
        cards.forEach { list.addView(it.second, style.below(8)) }
        return ScrollView(this).apply {
            addView(list)
            setOnScrollChangeListener { _, _, _, _, _ -> list.redraw() }
        }
    }

    private fun logo(
        app: String,
        size: Int,
    ) = apps.icon(app)?.apply { setBounds(0, 0, style.dp(size), style.dp(size)) }

    private fun card(
        app: String,
        heading: String,
        words: String,
        time: Long,
        onOpen: () -> Unit,
        onHold: (() -> Unit)? = null,
    ): View {
        // Not a pane: that one draws rules between its rows.
        val card = style.column()
        card.background = style.glass(CARD_RADIUS)
        card.setPadding(style.dp(16), style.dp(12), style.dp(16), style.dp(12))
        val hidden = user.hiddenOnCards
        val ago =
            if (ChatPart.TIME.name in hidden) {
                ""
            } else {
                "  ·  " + DateUtils.getRelativeTimeSpanString(time)
            }
        val top = style.caption(heading + ago)
        top.setCompoundDrawablesRelative(logo(app, CARD_LOGO), null, null, null)
        top.compoundDrawablePadding = style.dp(8)
        top.gravity = Gravity.CENTER_VERTICAL
        card.addView(top)
        val body = style.text(words, Style.Text.BODY)
        if (ChatPart.WHOLE.name in hidden) {
            body.maxLines = SHORT
            body.ellipsize = TextUtils.TruncateAt.END
        }
        card.addView(body, style.below(4))
        card.isClickable = true
        card.isFocusable = true
        card.setOnClickListener { onOpen() }
        if (onHold != null) {
            card.setOnLongClickListener {
                onHold()
                true
            }
        }
        return card
    }

    private fun open(
        app: String,
        url: String,
    ) {
        val intent =
            if (url.isEmpty()) {
                packageManager.getLaunchIntentForPackage(app)
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
            } ?: return
        // Its own task, or the Home button would end it together with this screen.
        if (!open(intent)) Toast.makeText(this, R.string.app_refused, Toast.LENGTH_LONG).show()
    }

    private fun confirmRemove(entry: HistoryStore.Entry) =
        showSheet(style, getString(R.string.delete)) { body, close ->
            body.addView(style.text(entry.text, Style.Text.BODY, tint = style.muted).apply { maxLines = SHORT })
            val yes =
                style.button(getString(R.string.delete), drawable = R.drawable.ic_check) {
                    history.remove(entry)
                    close()
                    show()
                }
            body.addView(yes, style.below(16))
            body.addView(style.button(getString(R.string.cancel), primary = false) { close() }, style.below(4))
        }

    private fun confirmClear() =
        showSheet(style, getString(R.string.clear_history)) { body, close ->
            val yes =
                style.button(getString(R.string.clear_history), drawable = R.drawable.ic_check) {
                    history.clear()
                    close()
                    show()
                }
            body.addView(yes, style.below(16))
            body.addView(style.button(getString(R.string.cancel), primary = false) { close() }, style.below(4))
        }

    private fun chooseWhatShows() =
        showSheet(style, getString(R.string.on_cards)) { body, close ->
            val pane = style.pane()
            ChatPart.entries.forEach { part ->
                val row =
                    style.toggle(getString(part.label), checked = part.name !in user.hiddenOnCards) { on ->
                        user.hiddenOnCards =
                            if (on) user.hiddenOnCards - part.name else user.hiddenOnCards + part.name
                        show()
                    }
                with(style) { pane.row(row) }
            }
            body.addView(pane, style.below(12))
            val clear =
                style.button(getString(R.string.clear_history), primary = false) {
                    close()
                    confirmClear()
                }
            body.addView(clear, style.below(12))
        }

    private companion object {
        const val PAGE = "page"
        const val SHORT = 3
        const val CHIP_LOGO = 20
        const val CARD_LOGO = 24
        const val CARD_RADIUS = 24
    }
}

/** What can go on a card. */
enum class ChatPart(
    val label: Int,
) {
    SENT(R.string.you_sent),
    REPLIES(R.string.on_cards_replies),
    LINKS(R.string.on_cards_links),
    TIME(R.string.on_cards_time),
    WHOLE(R.string.on_cards_whole),
}
