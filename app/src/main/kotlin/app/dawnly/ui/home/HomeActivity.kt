package app.dawnly.ui.home

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Telephony
import android.telecom.TelecomManager
import android.text.format.DateFormat
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.window.OnBackInvokedDispatcher
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.data.Card
import app.dawnly.data.CardStore
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.CardViews
import app.dawnly.ui.Style
import app.dawnly.ui.icon
import app.dawnly.ui.open
import app.dawnly.ui.panel.PanelActivity
import app.dawnly.ui.showScreen
import app.dawnly.ui.today.TodayActivity

/** The home screen: the time, what needs you, one place to ask, four apps. */
class HomeActivity : Activity() {
    private val style by lazy { Style(this) }
    private val apps by lazy { AiApps(this) }
    private val store by lazy { CardStore(this) }
    private val cardViews by lazy { CardViews(this, style, ::show) }
    private lateinit var screen: LinearLayout
    private var atEnd = true
    private val swipes by lazy {
        GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onFling(
                    down: MotionEvent?,
                    up: MotionEvent,
                    velocityX: Float,
                    velocityY: Float,
                ): Boolean {
                    val upward =
                        atEnd && down != null && down.y - up.y > style.dp(SWIPE_DP) &&
                            -velocityY > kotlin.math.abs(velocityX)
                    if (upward) openDrawer()
                    return upward
                }
            },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = showScreen(style)
        // Back has nowhere to go from the home screen.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {}
        }
        DawnlyListener.reconnect(this)
    }

    override fun onResume() {
        super.onResume()
        DawnlyListener.onChange = ::show
        show()
    }

    override fun onPause() {
        DawnlyListener.onChange = null
        cardViews.hideAgain()
        super.onPause()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // With large text the screen scrolls; a swipe up opens the list only from its end.
        if (event.actionMasked == MotionEvent.ACTION_DOWN) atEnd = !(screen.parent as View).canScrollVertically(1)
        // What was a swipe must not also click what it started on.
        if (swipes.onTouchEvent(event)) event.action = MotionEvent.ACTION_CANCEL
        return super.dispatchTouchEvent(event)
    }

    /** Below Android 13. From the home screen Back has nowhere to go. */
    @Deprecated("Replaced by the back callback above")
    @Suppress("MissingSuperCall")
    @SuppressLint("GestureBackNavigation")
    override fun onBackPressed() = Unit

    private fun show() {
        screen.removeAllViews()
        screen.addView(style.clock(null, CLOCK_SP, thin = true), style.below(20))
        val day = DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "EEEEdMMMM")
        screen.addView(style.clock(day, Style.Text.BODY.size))
        screen.addView(View(this), LinearLayout.LayoutParams(Style.MATCH, 0, 1f))

        val cards = store.load().filter(UserStore(this)::shows)
        if (cards.isNotEmpty()) screen.addView(slab(cards.take(CARDS)), style.below(8))
        if (cards.size > CARDS) {
            val rest = cards.size - CARDS
            val more = resources.getQuantityString(R.plurals.more_in_today, rest, rest)
            screen.addView(style.button(more, primary = false) { openToday() }, style.below(4))
        }
        screen.addView(askBar(), style.below(12))
        screen.addView(dock(), style.below(10))
    }

    /** The newest cards share one pane, parted by hairlines. */
    private fun slab(cards: List<Card>) =
        style.column().apply {
            background = style.glass(SLAB_RADIUS)
            setPadding(0, style.dp(4), 0, style.dp(4))
            cards.forEachIndexed { index, card ->
                if (index > 0) addView(style.divider())
                addView(cardViews.view(card, pane = false))
            }
        }

    private fun askBar() =
        style.panelRow().apply {
            val hint = style.text(getString(R.string.home_ask), Style.Text.BODY, tint = style.muted)
            addView(hint, style.filling())
            val talk =
                style.iconButton(
                    R.drawable.ic_mic,
                    getString(R.string.widget_talk),
                    style.accent,
                    style.onAccent,
                )
            talk.setOnClickListener { ask(talk = true) }
            addView(talk, LinearLayout.LayoutParams(style.dp(48), style.dp(48)))
            setOnClickListener { ask(talk = false) }
        }

    private fun dock() =
        style.row().apply {
            background = style.glass(TRAY_RADIUS)
            setPadding(style.dp(4), style.dp(12), style.dp(4), style.dp(10))
            val user = UserStore(this@HomeActivity)
            val assistant = apps.shown(apps.targets(false), user.chosenApps).firstOrNull()
            listOfNotNull(phone(), messages(), camera(), assistant).distinct().forEach { packageName ->
                val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return@forEach
                val cell = style.appCell(apps.name(packageName), apps.icon(packageName)) { open(launch) }
                addView(cell, style.filling())
            }
            val mark = style.tile(R.drawable.ic_apps, R.color.group_other)
            addView(style.appCell(getString(R.string.all_apps), mark) { openDrawer() }, style.filling())
        }

    private fun phone() = getSystemService(TelecomManager::class.java).defaultDialerPackage

    private fun messages() = Telephony.Sms.getDefaultSmsPackage(this)

    private fun camera() = handler(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

    /** The default app, or with none chosen the phone's own one rather than the system's chooser. */
    private fun handler(intent: Intent): String? {
        val preferred = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        val name = preferred?.activityInfo?.packageName
        if (name != null && packageManager.getLaunchIntentForPackage(name) != null) return name
        return packageManager
            .queryIntentActivities(intent, PackageManager.MATCH_SYSTEM_ONLY)
            .firstOrNull()
            ?.activityInfo
            ?.packageName
    }

    private fun ask(talk: Boolean) {
        startActivity(Intent(this, PanelActivity::class.java).putExtra(PanelActivity.EXTRA_TALK, talk))
    }

    private fun openToday() = startActivity(Intent(this, TodayActivity::class.java))

    private fun openDrawer() = startActivity(Intent(this, DrawerActivity::class.java))

    private companion object {
        const val CARDS = 3
        const val SLAB_RADIUS = 30
        const val TRAY_RADIUS = 34
        const val CLOCK_SP = 84f
        const val SWIPE_DP = 96
    }
}
