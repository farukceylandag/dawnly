package app.dawnly.ui.today

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.view.Gravity
import android.widget.LinearLayout
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.core.Group
import app.dawnly.data.Card
import app.dawnly.data.CardStore
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.CardViews
import app.dawnly.ui.Style
import app.dawnly.ui.icon
import app.dawnly.ui.label
import app.dawnly.ui.open
import app.dawnly.ui.openBackgroundSettings
import app.dawnly.ui.openNotificationAccess
import app.dawnly.ui.panel.PanelActivity
import app.dawnly.ui.settings.SettingsActivity
import app.dawnly.ui.showScreen
import app.dawnly.ui.tint
import app.dawnly.ui.widget.TodayWidget

/** Everything that arrived, by group. */
class TodayActivity : Activity() {
    private val style by lazy { Style(this) }
    private val store by lazy { CardStore(this) }
    private val apps by lazy { AiApps(this) }
    private val expanded = HashSet<String>()
    private val cardViews by lazy { CardViews(this, style, ::show) }
    private var hintDue = false
    private var firstShow = true
    private lateinit var list: LinearLayout
    private val showHint =
        Runnable {
            hintDue = true
            show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = showScreen(style, footer = footer())
        DawnlyListener.reconnect(this)
    }

    override fun onResume() {
        super.onResume()
        DawnlyListener.onChange = ::show
        hintDue = false
        show()
        // Binding takes a moment after a cold start: only then is a missing listener worth reporting.
        list.postDelayed(showHint, BIND_GRACE_MILLIS)
    }

    override fun onPause() {
        TodayWidget.update(this)
        DawnlyListener.onChange = null
        list.removeCallbacks(showHint)
        cardViews.hideAgain()
        super.onPause()
    }

    private fun show() {
        list.removeAllViews()
        list.addView(header())
        addAccessHint()
        val user = UserStore(this)
        val all = store.load()
        val cards = all.filter(user::shows)
        if (cards.isEmpty()) {
            val why = getString(if (all.isEmpty()) R.string.no_cards else R.string.all_hidden)
            list.addView(style.text(why, Style.Text.BODY, tint = style.muted), style.below(24))
        }
        val byGroup = cards.groupBy { it.group }
        Group.entries.forEach { group ->
            val members = byGroup[group] ?: return@forEach
            list.addView(
                style.label("${getString(group.label)}  ${members.size}", group.icon, group.tint),
                style.below(18),
            )
            if (group == Group.SOCIAL) {
                addByApp(members)
            } else {
                val pane = style.pane()
                members.forEach { addCard(pane, it) }
                list.addView(pane, style.below(8))
            }
        }
        if (firstShow) {
            firstShow = false
            repeat(list.childCount) { style.arrive(list.getChildAt(it), it) }
        }
    }

    private fun addCard(
        pane: LinearLayout,
        card: Card,
    ) = with(style) { pane.row(cardViews.view(card)) }

    private fun header() =
        style.row().apply {
            val words = style.column()
            words.addView(style.text(getString(R.string.today), Style.Text.DISPLAY, Style.Weight.STRONG))
            words.addView(style.text(today(), Style.Text.SMALL, tint = style.muted))
            addView(words, style.filling())
        }

    /** What is done to the whole list sits under the thumb. */
    private fun footer() =
        style.row().apply {
            val clear =
                style.chip(getString(R.string.clear_all), R.drawable.ic_check) {
                    // Cards of switched-off groups and apps are not on screen, so they stay.
                    store.remove(store.load().filter(UserStore(this@TodayActivity)::shows).map { it.key })
                    UserStore(this@TodayActivity).lastQuestion = ""
                    show()
                }
            // Pushed to the end of the row, next to Settings.
            gravity = Gravity.END
            addView(
                clear,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
            val settings = style.iconButton(R.drawable.ic_settings, getString(R.string.settings))
            settings.setOnClickListener { startActivity(Intent(this@TodayActivity, SettingsActivity::class.java)) }
            addView(settings, LinearLayout.LayoutParams(style.dp(48), style.dp(48)).apply { marginStart = style.dp(8) })
        }

    /** Without access, or without HyperOS Autostart, no card can arrive: say which one is missing. */
    private fun addAccessHint() {
        val allowed = DawnlyListener.isAllowed(this)
        if (allowed && (DawnlyListener.isConnected || !hintDue)) return
        val text = getString(if (allowed) R.string.autostart_off else R.string.access_off)
        val hint =
            style.chip(text, R.drawable.ic_warn, selected = true) {
                if (allowed) openBackgroundSettings() else openNotificationAccess()
            }
        list.addView(hint, style.below(12))
    }

    /** Social is loud: one row per app, opened on tap. */
    private fun addByApp(cards: List<Card>) {
        cards.groupBy { it.packageName }.forEach { (packageName, members) ->
            val title = "${apps.name(packageName)}  ·  ${members.size}"
            val row =
                style.chip(title, R.drawable.ic_add, selected = packageName in expanded) {
                    if (!expanded.remove(packageName)) expanded.add(packageName)
                    show()
                }
            list.addView(row, style.below(8))
            if (packageName in expanded) {
                val pane = style.pane()
                members.forEach { addCard(pane, it) }
                list.addView(pane, style.below(8))
            }
        }
    }

    private fun today(): String {
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_NO_YEAR
        return DateUtils.formatDateTime(this, System.currentTimeMillis(), flags)
    }

    private companion object {
        const val BIND_GRACE_MILLIS = 2000L
    }
}
