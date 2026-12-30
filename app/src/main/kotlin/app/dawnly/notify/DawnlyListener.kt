package app.dawnly.notify

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.dawnly.data.CardStore
import app.dawnly.ui.widget.TodayWidget

/** Receives notifications once the user grants access. Nothing leaves the phone. */
class DawnlyListener : NotificationListenerService() {
    private val reader by lazy { NotificationReader(this) }
    private val store by lazy { CardStore(this) }
    private val handler = Handler(Looper.getMainLooper())
    private val redrawWidget = Runnable { TodayWidget.update(this) }

    override fun onListenerConnected() {
        isConnected = true
        activeNotifications?.let { active ->
            waiting = dotted(active)
            store.keepLive(active.mapTo(HashSet()) { it.key })
            active.forEach(::keep)
        }
        changed()
    }

    override fun onListenerDisconnected() {
        isConnected = false
        waiting = emptySet()
        onChange?.invoke()
        // Access may just have been taken away: the widget must not keep showing what it had.
        TodayWidget.update(this)
    }

    override fun onNotificationPosted(notification: StatusBarNotification) {
        val news = notification.isClearable && notification.packageName !in waiting
        if (news) waiting += notification.packageName
        if (keep(notification) || news) changed()
    }

    override fun onNotificationRemoved(notification: StatusBarNotification) {
        val before = waiting
        waiting = activeNotifications?.let(::dotted).orEmpty()
        val card = store.onNotificationRemoved(notification.key)
        if (card) openIntents.remove(notification.key)
        if (card || waiting != before) changed()
    }

    /** The apps with something that can be swiped away: what a dot on an icon stands for. */
    private fun dotted(active: Array<StatusBarNotification>) =
        active.filter { it.isClearable }.mapTo(HashSet()) { it.packageName }.toSet()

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

        /** Package names with a notification waiting. */
        var waiting: Set<String> = emptySet()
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
