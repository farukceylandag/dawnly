package app.dawnly.notify

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.dawnly.data.CardStore
import app.dawnly.ui.widget.StatWidgets
import app.dawnly.ui.widget.TodayWidget

/** Receives notifications once the user grants access. Nothing leaves the phone. */
class DawnlyListener : NotificationListenerService() {
    private val reader by lazy { NotificationReader(this) }
    private val store by lazy { CardStore(this) }
    private val handler = Handler(Looper.getMainLooper())
    private val redrawWidget = Runnable { TodayWidget.update(this) }
    private val redrawStats = Runnable { StatWidgets.update(this) }
    private val music by lazy { NowPlaying(this) }
    private var battery = ""

    /** The battery speaks often; only a new percentage or plug is worth a redraw. */
    private val power =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                val now = "${intent.getIntExtra(
                    BatteryManager.EXTRA_LEVEL,
                    0,
                )}/${intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)}"
                if (now != battery) {
                    battery = now
                    statsChanged()
                }
            }
        }
    private var watching = false

    /** Notifications that can be swiped away, by key: what a dot on an icon stands for. */
    private val dottable = HashMap<String, String>()

    override fun onListenerConnected() {
        isConnected = true
        if (!watching) {
            watching = true
            registerReceiver(power, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            music.watch(handler, ::statsChanged)
        }
        statsChanged()
        activeNotifications?.let { active ->
            dottable.clear()
            active.forEach(::note)
            store.keepLive(active.mapTo(HashSet()) { it.key })
            active.forEach(::keep)
        }
        changed()
    }

    override fun onListenerDisconnected() {
        isConnected = false
        unwatch()
        StatWidgets.update(this)
        dottable.clear()
        waiting = emptyMap()
        onChange?.invoke()
        // Access may just have been taken away: the widget must not keep showing what it had.
        TodayWidget.update(this)
    }

    override fun onDestroy() {
        unwatch()
        super.onDestroy()
    }

    private fun unwatch() {
        if (!watching) return
        watching = false
        unregisterReceiver(power)
        music.stop()
    }

    private fun statsChanged() {
        handler.removeCallbacks(redrawStats)
        handler.postDelayed(redrawStats, WIDGET_DELAY_MILLIS)
    }

    override fun onNotificationPosted(notification: StatusBarNotification) {
        val news = note(notification)
        if (keep(notification) || news) changed()
    }

    /** Badges can be switched off for an app while its notifications are still up. */
    override fun onNotificationRankingUpdate(rankingMap: RankingMap) {
        val news = activeNotifications.orEmpty().fold(false) { changed, one -> note(one) || changed }
        if (news) changed()
    }

    override fun onNotificationRemoved(notification: StatusBarNotification) {
        val news = dottable.remove(notification.key) != null && recount()
        val card = store.onNotificationRemoved(notification.key)
        if (card) openIntents.remove(notification.key)
        if (card || news) changed()
    }

    /** True if this changes which apps are waiting. */
    private fun note(notification: StatusBarNotification): Boolean {
        // A group's summary stands for the others; counting it too would be one more than there is.
        val summary = notification.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
        val ranking = Ranking()
        val badged = !currentRanking.getRanking(notification.key, ranking) || ranking.canShowBadge()
        if (notification.isClearable && !summary && badged) {
            // A work or private copy counts apart from the owner's own.
            val serial =
                getSystemService(UserManager::class.java)
                    .getSerialNumberForUser(notification.user)
                    .takeIf { notification.user != Process.myUserHandle() }
            dottable[notification.key] = notification.packageName + serial?.let { "#$it" }.orEmpty()
        } else {
            dottable.remove(notification.key)
        }
        return recount()
    }

    private fun recount(): Boolean {
        val before = waiting
        waiting = dottable.values.groupingBy { it }.eachCount()
        return waiting != before
    }

    /** Whoever shows the cards hears about it: an open screen and the widget. */
    private fun changed() {
        onChange?.invoke()
        // A progress bar posts many times a second; the widget is drawn once they settle.
        handler.removeCallbacks(redrawWidget)
        handler.postDelayed(redrawWidget, WIDGET_DELAY_MILLIS)
    }

    private fun keep(notification: StatusBarNotification): Boolean {
        val card = reader.read(notification) ?: return false
        notification.notification.contentIntent?.let { openIntents[card.key] = it }
        return store.put(card)
    }

    companion object {
        private const val WIDGET_DELAY_MILLIS = 500L

        /** False while the system has not bound the service, for example without Autostart on HyperOS. */
        var isConnected = false
            private set

        /** How many notifications wait, by package name. */
        var waiting: Map<String, Int> = emptyMap()
            private set

        /** Set by the screen that is showing cards. Listener callbacks arrive on the main thread. */
        var onChange: (() -> Unit)? = null

        /** A PendingIntent cannot be saved: after a restart a card just opens its app. */
        val openIntents = HashMap<String, PendingIntent>()

        fun isAllowed(context: Context): Boolean =
            context
                .getSystemService(NotificationManager::class.java)
                .isNotificationListenerAccessGranted(component(context))

        /** After an update the system may leave the listener unbound. */
        fun reconnect(context: Context) {
            if (!isConnected && isAllowed(context)) requestRebind(component(context))
        }

        private fun component(context: Context) = ComponentName(context, DawnlyListener::class.java)
    }
}
