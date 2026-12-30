package app.dawnly.ui.welcome

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.Style
import app.dawnly.ui.openBackgroundSettings
import app.dawnly.ui.openNotificationAccess
import app.dawnly.ui.panel.PanelDialogs
import app.dawnly.ui.showScreen

/** First run: notification access, Autostart where the phone needs it, then the apps to ask. */
class WelcomeActivity : Activity() {
    private enum class Step { NOTIFICATIONS, AUTOSTART, APPS }

    private val style by lazy { Style(this) }
    private val apps by lazy { AiApps(this) }
    private val user by lazy { UserStore(this) }
    private lateinit var screen: LinearLayout
    private var step = Step.NOTIFICATIONS
    private var autostartOpened = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            step = Step.entries[it.getInt(STATE_STEP)]
            autostartOpened = it.getBoolean(STATE_OPENED)
        }
        screen = showScreen(style)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STEP, step.ordinal)
        outState.putBoolean(STATE_OPENED, autostartOpened)
    }

    /** Coming back from a settings page moves on by itself. */
    override fun onResume() {
        super.onResume()
        if (step == Step.NOTIFICATIONS && DawnlyListener.isAllowed(this)) step = afterNotifications()
        if (step == Step.AUTOSTART && autostartOpened) step = Step.APPS
        show()
    }

    private fun afterNotifications() =
        if (Build.MANUFACTURER.equals("xiaomi", ignoreCase = true)) Step.AUTOSTART else Step.APPS

    private fun show() {
        screen.removeAllViews()
        // Words and buttons sit low, within reach of the thumb.
        screen.addView(View(this), LinearLayout.LayoutParams(Style.MATCH, 0, 1f))
        when (step) {
            Step.NOTIFICATIONS -> {
                page(R.drawable.ic_logo, R.string.welcome_see_title, R.string.welcome_see_body)
                choice(
                    R.string.allow_notifications,
                    R.drawable.ic_bell,
                    { openNotificationAccess() },
                    R.string.not_now,
                ) {
                    step = afterNotifications()
                    show()
                }
            }

            Step.AUTOSTART -> {
                page(R.drawable.ic_power, R.string.welcome_keep_title, R.string.welcome_keep_body)
                val start = {
                    autostartOpened = true
                    openBackgroundSettings()
                }
                choice(R.string.open_autostart, R.drawable.ic_power, start, R.string.skip) {
                    step = Step.APPS
                    show()
                }
            }

            Step.APPS -> {
                showApps()
            }
        }
    }

    private fun page(
        mark: Int,
        title: Int,
        body: Int,
    ) {
        screen.addView(
            style.badge(mark),
            LinearLayout.LayoutParams(style.dp(64), style.dp(64)).apply {
                bottomMargin =
                    style.dp(20)
            },
        )
        screen.addView(style.text(getString(title), Style.Text.DISPLAY, Style.Weight.STRONG))
        screen.addView(style.text(getString(body), Style.Text.BODY, tint = style.muted), style.below(10))
    }

    private fun choice(
        main: Int,
        mark: Int,
        onMain: () -> Unit,
        other: Int,
        onOther: () -> Unit,
    ) {
        screen.addView(
            style.button(getString(main), drawable = mark) {
                onMain()
            },
            style.below(24, height = style.dp(BUTTON_DP)),
        )
        screen.addView(
            style.button(getString(other), primary = false) { onOther() },
            style.below(4, height = style.dp(BUTTON_DP)),
        )
    }

    /** Only the likely ones, so that the button stays in sight. The rest are one tap away. */
    private fun showApps() {
        screen.addView(style.text(getString(R.string.welcome_apps_title), Style.Text.DISPLAY, Style.Weight.STRONG))
        val targets = apps.targets(false)
        val selected = apps.shown(targets, user.chosenApps).toSet()
        val pane = style.pane()
        screen.addView(pane, style.below(20))
        (selected + apps.shown(targets, null)).sortedBy { apps.name(it).lowercase() }.forEach { target ->
            val row =
                style.toggle(apps.name(target), checked = target in selected, picture = apps.icon(target)) { on ->
                    val now = apps.shown(targets, user.chosenApps).toSet()
                    user.chosenApps = if (on) now + target else now - target
                }
            with(style) { pane.row(row) }
        }
        val others =
            style.link(getString(R.string.choose_apps), picture = style.tile(R.drawable.ic_apps, R.color.group_mail)) {
                PanelDialogs(this, style, apps).pickApps(targets, apps.shown(targets, user.chosenApps).toSet()) {
                    user.chosenApps = apps.merged(it, targets, user.chosenApps)
                    show()
                }
            }
        with(style) { pane.row(others) }
        val done =
            style.button(getString(R.string.done), drawable = R.drawable.ic_check) {
                user.welcomed = true
                finish()
            }
        screen.addView(done, style.below(16, height = style.dp(BUTTON_DP)))
    }

    private companion object {
        const val STATE_STEP = "step"
        const val STATE_OPENED = "opened"
        const val BUTTON_DP = 56
    }
}
