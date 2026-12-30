package app.dawnly.ui.settings

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.core.Group
import app.dawnly.data.UserStore
import app.dawnly.ui.Style
import app.dawnly.ui.label
import app.dawnly.ui.panel.PanelDialogs
import app.dawnly.ui.showScreen
import app.dawnly.ui.showSheet

class SettingsActivity : Activity() {
    private val style by lazy { Style(this) }
    private val apps by lazy { AiApps(this) }
    private val user by lazy { UserStore(this) }
    private val dialogs by lazy { PanelDialogs(this, style, apps) }
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = showScreen(style)
    }

    override fun onResume() {
        super.onResume()
        show()
    }

    private fun show() {
        list.removeAllViews()
        list.addView(style.text(getString(R.string.settings), Style.Text.DISPLAY, Style.Weight.STRONG))

        section(R.string.your_ai_apps)
        val chosen = apps.shown(apps.targets(false), user.chosenApps)
        val names = chosen.joinToString { apps.name(it) }.ifEmpty { getString(R.string.choose_apps) }
        row(style.link(names) { pickApps() })

        section(R.string.settings_groups)
        Group.entries.forEach(::addGroup)

        section(R.string.settings_more)
        row(
            style.link(
                getString(R.string.apps_in_today),
            ) { startActivity(Intent(this, TodayAppsActivity::class.java)) },
        )
        row(style.link(getString(R.string.commands), user.commands.joinToString { it.name }) { showCommands() })
        row(style.link(getString(R.string.privacy)) { showPrivacy() })
    }

    private fun section(title: Int) = list.addView(style.label(getString(title)), style.below(18))

    private fun row(view: View) = list.addView(view, style.below(8))

    private fun addGroup(group: Group) {
        val note = if (group == Group.MONEY) getString(R.string.money_hidden) else ""
        row(
            style.toggle(getString(group.label), note, group.name !in user.hiddenGroups) { on ->
                user.hiddenGroups = if (on) user.hiddenGroups - group.name else user.hiddenGroups + group.name
            },
        )
    }

    private fun pickApps() {
        val targets = apps.targets(false)
        dialogs.pickApps(targets, apps.shown(targets, user.chosenApps).toSet()) {
            user.chosenApps = apps.merged(it, targets, user.chosenApps)
            show()
        }
    }

    private fun showCommands() {
        dialogs.commands(
            user.commands,
            onDelete = { command ->
                dialogs.deleteCommand(command) {
                    user.commands -= command
                    show()
                }
            },
            onAdd = ::addCommand,
        )
    }

    private fun addCommand() {
        dialogs.newCommand(apps.shown(apps.targets(false), user.chosenApps), "") {
            user.commands += it
            show()
        }
    }

    private fun showPrivacy() {
        showSheet(style, getString(R.string.privacy)) { body, _ ->
            body.addView(style.text(getString(R.string.privacy_body), Style.Text.BODY), style.below(12))
        }
    }
}
