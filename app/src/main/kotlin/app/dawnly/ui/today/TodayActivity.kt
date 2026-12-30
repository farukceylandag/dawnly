package app.dawnly.ui.today

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.core.Group
import app.dawnly.core.Redactor
import app.dawnly.data.Card
import app.dawnly.data.CardStore
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.Style
import app.dawnly.ui.label
import app.dawnly.ui.panel.PanelActivity

/** Everything that arrived, by group. */
class TodayActivity : Activity() {
    private val style by lazy { Style(this) }
    private val store by lazy { CardStore(this) }
    private val apps by lazy { AiApps(this) }
    private val revealed = HashSet<String>()
    private val expanded = HashSet<String>()
    private var hintDue = false
    private lateinit var list: LinearLayout
    private val showHint =
        Runnable {
            hintDue = true
            show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = style.column()
        val scroll =
            ScrollView(this).apply {
                background = style.glow()
                addView(list)
                setOnApplyWindowInsetsListener { _, insets ->
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    list.setPadding(style.dp(16), bars.top + style.dp(12), style.dp(16), bars.bottom + style.dp(24))
                    insets
                }
            }
        setContentView(scroll)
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
        DawnlyListener.onChange = null
        list.removeCallbacks(showHint)
        revealed.clear()
        super.onPause()
    }

    private fun show() {
        list.removeAllViews()
        list.addView(header())
        addAccessHint()
        val cards = store.load()
        if (cards.isEmpty()) {
            list.addView(style.text(getString(R.string.no_cards), Style.Text.BODY, tint = style.muted), style.below(24))
        }
        val byGroup = cards.groupBy { it.group }
        Group.entries.forEach { group ->
            val members = byGroup[group] ?: return@forEach
            list.addView(style.label("${getString(group.label)}  ${members.size}"), style.below(18))
            if (group == Group.SOCIAL) addByApp(members) else members.forEach(::addCard)
        }
    }

    private fun header() =
        style.row().apply {
            addView(style.text(getString(R.string.today), Style.Text.DISPLAY, Style.Weight.STRONG), style.filling())
            addView(
                style.chip(getString(R.string.clear_all), R.drawable.ic_check) {
                    store.clear()
                    UserStore(this@TodayActivity).lastQuestion = ""
                    show()
                },
            )
        }

    /** Without access, or without HyperOS Autostart, no card can arrive: say which one is missing. */
    private fun addAccessHint() {
        val allowed = DawnlyListener.isAllowed(this)
        if (allowed && (DawnlyListener.isConnected || !hintDue)) return
        val text = getString(if (allowed) R.string.autostart_off else R.string.access_off)
        val hint =
            style.chip(text, R.drawable.ic_warn, selected = true) {
                if (allowed) openBackgroundSettings() else open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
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
            if (packageName in expanded) members.forEach(::addCard)
        }
    }

    private fun isSecret(card: Card) = card.group == Group.MONEY || Redactor.hasAmount("${card.title}\n${card.text}")

    private fun addCard(card: Card) {
        val hidden = isSecret(card) && card.key !in revealed
        val title = if (hidden) Redactor.hideAmounts(card.title) else card.title
        val body = if (hidden) Redactor.hideAmounts(card.text) else card.text

        val box = style.row()
        box.background = style.rounded(style.surface, 22)
        box.setPadding(style.dp(14), style.dp(12), style.dp(10), style.dp(12))
        box.addView(appIcon(card.packageName), LinearLayout.LayoutParams(style.dp(36), style.dp(36)))

        val words = style.column()
        val age = DateUtils.getRelativeTimeSpanString(card.time)
        val from = "${apps.name(card.packageName)}  ·  $age"
        words.addView(style.text(from, Style.Text.CAPTION, tint = style.muted, maxLines = 1))
        words.addView(style.text(title, Style.Text.BODY, Style.Weight.STRONG, maxLines = 1))
        if (body.isNotEmpty()) words.addView(style.text(body, Style.Text.SMALL, maxLines = 2))
        box.addView(words, style.filling(gap = 12))

        val ask = style.iconButton(R.drawable.ic_second, getString(R.string.ask_ai))
        ask.setOnClickListener { askAbout(title, body) }
        box.addView(ask, LinearLayout.LayoutParams(style.dp(48), style.dp(48)).apply { marginStart = style.dp(8) })

        box.setOnClickListener {
            if (hidden) {
                revealed.add(card.key)
                show()
            } else {
                openSource(card)
            }
        }
        list.addView(box, style.below(8))
    }

    private fun appIcon(packageName: String) =
        ImageView(this).apply {
            importantForAccessibility = ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO
            try {
                setImageDrawable(packageManager.getApplicationIcon(packageName))
            } catch (_: PackageManager.NameNotFoundException) {
                setImageResource(R.drawable.ic_logo)
            }
        }

    /** Opens the panel filled in. Nothing is sent until the user taps send there. */
    private fun askAbout(
        title: String,
        body: String,
    ) {
        val intent =
            Intent(this, PanelActivity::class.java)
                .setAction(Intent.ACTION_PROCESS_TEXT)
                .putExtra(Intent.EXTRA_PROCESS_TEXT, "$title\n$body")
        startActivity(intent)
    }

    private fun openSource(card: Card) {
        val exact = DawnlyListener.openIntents[card.key]
        if (exact != null && send(exact)) return
        val launch = packageManager.getLaunchIntentForPackage(card.packageName)
        if (launch == null) toast(R.string.app_refused) else open(launch)
    }

    private fun send(intent: PendingIntent): Boolean =
        try {
            val options = ActivityOptions.makeBasic()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION") // the replacement constant only exists from API 36
                options.pendingIntentBackgroundActivityStartMode =
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }
            intent.send(this, 0, null, null, null, null, options.toBundle())
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        }

    /** HyperOS binds the listener only with Autostart on. Other systems get the app's own page. */
    private fun openBackgroundSettings() {
        val autostart =
            Intent().setComponent(
                ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity",
                ),
            )
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        if (!open(autostart)) open(details)
    }

    private fun open(intent: Intent): Boolean =
        try {
            startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private companion object {
        const val BIND_GRACE_MILLIS = 2000L
    }
}
