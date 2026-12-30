package app.dawnly.ui.settings

import android.app.Activity
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.data.UserStore
import app.dawnly.data.readAtMost
import app.dawnly.ui.Style
import app.dawnly.ui.icon
import app.dawnly.ui.open
import app.dawnly.ui.panel.PanelDialogs
import app.dawnly.ui.photoFile
import app.dawnly.ui.showScreen
import app.dawnly.ui.showSheet
import app.dawnly.ui.unlockThen
import app.dawnly.ui.widget.TodayWidget
import java.io.IOException

class SettingsActivity : Activity() {
    private val style by lazy { Style(this) }
    private val shownOn by lazy { ground() }

    private fun ground() =
        "${user.background} ${user.tone} ${user.font} ${user.accent} ${photoFile(this).lastModified()}"

    private val apps by lazy { AiApps(this) }
    private val user by lazy { UserStore(this) }
    private val dialogs by lazy { PanelDialogs(this, style, apps) }
    private lateinit var list: LinearLayout
    private lateinit var pane: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = showScreen(style)
        shownOn // read now, before anything can change it
    }

    override fun onResume() {
        super.onResume()
        if (Style(this).accent != style.accent || ground() != shownOn) return recreate()
        show()
    }

    private fun show() {
        list.removeAllViews()
        list.addView(style.text(getString(R.string.settings), Style.Text.DISPLAY, Style.Weight.STRONG))

        val chosen = apps.shown(apps.targets(false), user.chosenApps)
        val names = chosen.joinToString { apps.name(it) }.ifEmpty { getString(R.string.choose_apps) }
        val icons = style.stack(chosen.mapNotNull(apps::icon).take(SHOWN))
        val asked = style.link(getString(R.string.your_ai_apps), names, icons) { pickApps() }
        list.addView(asked, style.below(18))

        newPane()
        row(entry(R.string.look, R.drawable.ic_settings) { startActivity(Intent(this, LookActivity::class.java)) })
        row(entry(R.string.today, R.drawable.ic_bell) { startActivity(Intent(this, TodayAppsActivity::class.java)) })
        row(homeRow())
        val widgets = getSystemService(AppWidgetManager::class.java)
        if (widgets.isRequestPinAppWidgetSupported) {
            row(
                entry(R.string.widget_add, R.drawable.ic_apps) {
                    widgets.requestPinAppWidget(ComponentName(this, TodayWidget::class.java), null, null)
                },
            )
        }
        val saved = user.commands.joinToString { it.name }
        row(entry(R.string.commands, R.drawable.ic_star, saved) { showCommands() })

        newPane()
        row(entry(R.string.back_up, R.drawable.ic_save) { pickFile(Intent.ACTION_CREATE_DOCUMENT, BACKUP_REQUEST) })
        row(entry(R.string.restore, R.drawable.ic_restore) { pickFile(Intent.ACTION_OPEN_DOCUMENT, RESTORE_REQUEST) })
        row(entry(R.string.privacy, R.drawable.ic_lock) { showPrivacy() })
    }

    private fun entry(
        title: Int,
        glyph: Int,
        note: String = "",
        onClick: () -> Unit,
    ) = style.link(getString(title), note, style.tile(glyph, R.color.tile)) { onClick() }

    override fun onPause() {
        super.onPause()
        TodayWidget.update(this)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        val file = data?.data ?: return
        if (resultCode != RESULT_OK) return
        val said =
            when (requestCode) {
                BACKUP_REQUEST -> {
                    if (keepIn(file)) R.string.backed_up else R.string.file_failed
                }

                RESTORE_REQUEST -> {
                    // A backup may take the lock off hidden apps, so it asks for the lock first.
                    if (user.lockHidden) return unlockThen { restored(file) }
                    if (takeFrom(file)) R.string.restored else R.string.file_failed
                }

                else -> {
                    return
                }
            }
        Toast.makeText(this, said, Toast.LENGTH_LONG).show()
        if (said == R.string.restored) recreate()
    }

    private fun restored(file: Uri) {
        val said = if (takeFrom(file)) R.string.restored else R.string.file_failed
        Toast.makeText(this, said, Toast.LENGTH_LONG).show()
        if (said == R.string.restored) recreate()
    }

    private fun pickFile(
        action: String,
        request: Int,
    ) {
        val pick =
            Intent(action)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "dawnly.json")
        @Suppress("DEPRECATION") // its replacement is in a library we do not carry
        startActivityForResult(pick, request)
    }

    private fun keepIn(file: Uri) =
        try {
            contentResolver.openOutputStream(file, "wt")?.use { it.write(user.backup().toByteArray()) } != null
        } catch (_: IOException) {
            false
        }

    private fun takeFrom(file: Uri): Boolean =
        try {
            val text =
                contentResolver.openInputStream(file)?.use {
                    it.readAtMost(LARGEST)?.decodeToString()
                }
            text != null && user.restore(text)
        } catch (_: IOException) {
            false
        }

    private fun homeRow(): View {
        val state = getString(if (isHome()) R.string.on else R.string.off)
        return entry(R.string.home_app, R.drawable.ic_home, state) {
            when {
                isHome() -> open(Intent(Settings.ACTION_HOME_SETTINGS))
                Build.MANUFACTURER.equals("xiaomi", ignoreCase = true) -> warnAboutGestures()
                else -> becomeHome()
            }
        }
    }

    private fun isHome() = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)

    private fun becomeHome() {
        val request = getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME)
        startActivityForResult(request, HOME_REQUEST)
    }

    /** HyperOS falls back to three-button navigation with another home app: say so before, not after. */
    private fun warnAboutGestures() {
        showSheet(style, getString(R.string.home_warning_title)) { body, close ->
            body.addView(style.text(getString(R.string.home_warning_body), Style.Text.BODY), style.below(12))
            val yes =
                style.button(getString(R.string.make_home), drawable = R.drawable.ic_home) {
                    close()
                    becomeHome()
                }
            body.addView(yes, style.below(16))
            val no = style.button(getString(R.string.keep_home), primary = false) { close() }
            body.addView(no, style.below(4))
        }
    }

    private fun newPane() {
        pane = style.pane()
        list.addView(pane, style.below(14))
    }

    private fun row(view: View) = with(style) { pane.row(view) }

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

    private companion object {
        const val BACKUP_REQUEST = 20
        const val RESTORE_REQUEST = 21
        const val LARGEST = 1_000_000
        const val HOME_REQUEST = 1
        const val SHOWN = 3
    }
}
