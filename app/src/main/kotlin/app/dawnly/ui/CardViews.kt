package app.dawnly.ui

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.text.format.DateUtils
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.core.Group
import app.dawnly.core.Redactor
import app.dawnly.data.Card
import app.dawnly.data.CardStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.panel.PanelActivity

/** A notification card as Today and the home screen show it. Sums stay hidden until tapped. */
class CardViews(
    private val activity: Activity,
    private val style: Style,
    /** The screen draws itself again: a sum was asked for, or a card was swiped away. */
    private val onChange: () -> Unit,
) {
    private val apps = AiApps(activity)
    private val revealed = HashSet<String>()

    fun hideAgain() = revealed.clear()

    fun view(card: Card): View {
        val hidden = isSecret(card) && card.key !in revealed
        val shown = if (hidden) masked(card) else card
        val title = shown.title
        val body = shown.text

        val box = style.row()
        box.background = style.glass(PANE_RADIUS)
        box.setPaddingRelative(style.dp(18), style.dp(14), style.dp(12), style.dp(14))
        box.addView(appIcon(card.packageName), LinearLayout.LayoutParams(style.dp(46), style.dp(46)))

        val words = style.column()
        val age = DateUtils.getRelativeTimeSpanString(card.time)
        val from = "${apps.name(card.packageName)}  ·  $age"
        words.addView(style.text(from, Style.Text.CAPTION, tint = style.muted, maxLines = 1))
        words.addView(style.text(title, Style.Text.BODY, Style.Weight.STRONG, maxLines = 1))
        if (body.isNotEmpty()) words.addView(style.text(body, Style.Text.SMALL, maxLines = 2))
        box.addView(words, style.filling(gap = 12))

        val ask = style.iconButton(R.drawable.ic_second, activity.getString(R.string.ask_ai))
        ask.setOnClickListener { askAbout(title, body) }
        box.addView(ask, LinearLayout.LayoutParams(style.dp(48), style.dp(48)).apply { marginStart = style.dp(8) })

        box.setOnClickListener {
            if (hidden) {
                revealed.add(card.key)
                onChange()
            } else {
                openSource(card)
            }
        }
        box.swipeAway(bothWays = true) {
            CardStore(activity).remove(listOf(card.key))
            onChange()
        }
        return box
    }

    companion object {
        private const val PANE_RADIUS = 26

        private fun isSecret(card: Card) =
            card.group == Group.MONEY || Redactor.hasAmount("${card.title}\n${card.text}")

        /** The card with its sums hidden, if it has any to hide. */
        fun masked(card: Card): Card {
            if (!isSecret(card)) return card
            return card.copy(title = Redactor.hideAmounts(card.title), text = Redactor.hideAmounts(card.text))
        }
    }

    private fun appIcon(packageName: String) =
        ImageView(activity).apply {
            importantForAccessibility = ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO
            setImageDrawable(apps.icon(packageName) ?: activity.getDrawable(R.drawable.ic_logo))
        }

    /** Opens the panel filled in. Nothing is sent until the user taps send there. */
    private fun askAbout(
        title: String,
        body: String,
    ) {
        val intent =
            Intent(activity, PanelActivity::class.java)
                .setAction(Intent.ACTION_PROCESS_TEXT)
                .putExtra(Intent.EXTRA_PROCESS_TEXT, "$title\n$body")
        activity.startActivity(intent)
    }

    /** The very conversation when the notification still offers it, else its app. */
    fun openSource(card: Card) {
        val exact = DawnlyListener.openIntents[card.key]
        if (exact != null && send(exact)) return
        val launch = activity.packageManager.getLaunchIntentForPackage(card.packageName)
        if (launch == null || !activity.open(launch)) {
            Toast.makeText(activity, R.string.app_refused, Toast.LENGTH_LONG).show()
        }
    }

    private fun send(intent: PendingIntent): Boolean =
        try {
            val options = ActivityOptions.makeBasic()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION") // the replacement constant only exists from API 36
                options.pendingIntentBackgroundActivityStartMode =
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }
            intent.send(activity, 0, null, null, null, null, options.toBundle())
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        }
}
