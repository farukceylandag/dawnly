package app.dawnly.ui.settings

import android.app.Activity
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.LinearLayout
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.core.Group
import app.dawnly.data.CardStore
import app.dawnly.data.UserStore
import app.dawnly.ui.Style
import app.dawnly.ui.icon
import app.dawnly.ui.label
import app.dawnly.ui.showScreen
import app.dawnly.ui.tint
import app.dawnly.ui.widget.TodayWidget

/** Switches single apps off in Today. Lists the apps that have sent something. */
class TodayAppsActivity : Activity() {
    private val style by lazy { Style(this) }
    private val apps by lazy { AiApps(this) }
    private val user by lazy { UserStore(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screen = showScreen(style)
        screen.addView(style.text(getString(R.string.today), Style.Text.DISPLAY, Style.Weight.STRONG))
        screen.addView(style.label(getString(R.string.settings_groups)), style.below(18))
        screen.addView(groups(), style.below(8))
        screen.addView(style.label(getString(R.string.apps_in_today)), style.below(18))
        val search = style.field(getString(R.string.search_apps), maxLines = 1)
        screen.addView(search, style.below(8))
        val list = style.column()
        screen.addView(list, style.below(6))

        val senders = CardStore(this).load().map { it.packageName }
        val all = (senders + user.hiddenApps).distinct().associateWith(apps::name)
        show(list, all, "")
        search.addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(
                    text: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) = Unit

                override fun onTextChanged(
                    text: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int,
                ) = show(list, all, text.toString().trim())

                override fun afterTextChanged(text: Editable?) = Unit
            },
        )
    }

    private fun groups(): LinearLayout {
        val pane = style.pane()
        Group.entries.forEach { group ->
            val note = if (group == Group.MONEY) getString(R.string.money_hidden) else ""
            val row =
                style.toggle(
                    getString(group.label),
                    note,
                    group.name !in user.hiddenGroups,
                    style.tile(group.icon, group.tint),
                ) { on ->
                    user.hiddenGroups = if (on) user.hiddenGroups - group.name else user.hiddenGroups + group.name
                }
            with(style) { pane.row(row) }
        }
        return pane
    }

    override fun onPause() {
        super.onPause()
        TodayWidget.update(this)
    }

    private fun show(
        list: LinearLayout,
        all: Map<String, String>,
        query: String,
    ) {
        list.removeAllViews()
        if (all.isEmpty()) {
            list.addView(style.text(getString(R.string.no_cards), Style.Text.BODY, tint = style.muted), style.below(18))
        }
        val pane = style.pane()
        all.entries
            .filter { it.value.contains(query, ignoreCase = true) }
            .sortedBy { it.value.lowercase() }
            .forEach { (packageName, name) ->
                val row =
                    style.toggle(
                        name,
                        checked = packageName !in user.hiddenApps,
                        picture = apps.icon(packageName),
                    ) { on ->
                        user.hiddenApps = if (on) user.hiddenApps - packageName else user.hiddenApps + packageName
                    }
                with(style) { pane.row(row) }
            }
        if (pane.childCount > 0) list.addView(pane, style.below(12))
    }
}
