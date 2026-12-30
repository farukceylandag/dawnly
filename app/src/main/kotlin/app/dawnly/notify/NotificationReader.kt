package app.dawnly.notify

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.StatusBarNotification
import app.dawnly.ai.AiApps
import app.dawnly.core.AppCatalog
import app.dawnly.core.NotificationShape
import app.dawnly.core.Redactor
import app.dawnly.core.Sorter
import app.dawnly.data.Card

/** Turns an Android notification into a card. */
class NotificationReader(
    private val context: Context,
    private val sorter: Sorter = Sorter(AppCatalog.bundled()),
) {
    /** Null when the notification is noise, our own, or empty. */
    fun read(source: StatusBarNotification): Card? {
        if (source.packageName == context.packageName) return null
        val group = sorter.sort(shapeOf(source)) ?: return null
        val extras = source.notification.extras
        val title = extras.firstText(Notification.EXTRA_CONVERSATION_TITLE, Notification.EXTRA_TITLE)
        val text = lastMessage(extras) ?: extras.firstText(Notification.EXTRA_BIG_TEXT, Notification.EXTRA_TEXT)
        if (title.isEmpty() && text.isEmpty()) return null
        return Card(
            key = source.key,
            packageName = source.packageName,
            group = group,
            title = Redactor.hideCodes(title).shortened(MAX_TITLE),
            text = Redactor.hideCodes(text).shortened(MAX_TEXT),
            time = source.postTime,
        )
    }

    private fun shapeOf(source: StatusBarNotification): NotificationShape {
        val notification = source.notification
        val template = notification.extras.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        return NotificationShape(
            packageName = source.packageName,
            category = notification.category,
            style = template.substringAfterLast('$'),
            isOngoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0,
            hasProgress = notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX) > 0,
            isGroupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            appCategory = appCategoryOf(source.packageName),
            isAssistant = source.packageName in AiApps.KNOWN,
        )
    }

    private fun appCategoryOf(packageName: String): Int =
        try {
            context.packageManager.getApplicationInfo(packageName, 0).category
        } catch (_: PackageManager.NameNotFoundException) {
            -1
        }

    private fun lastMessage(extras: Bundle): String? {
        val messages =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras
                    .getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)
                    ?.filterIsInstance<Bundle>()
            } else {
                @Suppress("DEPRECATION")
                extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.filterIsInstance<Bundle>()
            }
        return messages?.lastOrNull()?.getCharSequence("text")?.toString()
    }

    private fun Bundle.firstText(vararg keys: String): String =
        keys.firstNotNullOfOrNull { getCharSequence(it)?.toString()?.trim()?.ifEmpty { null } }.orEmpty()

    private fun String.shortened(max: Int) = if (length > max) take(max) + "…" else this

    private companion object {
        const val MAX_TITLE = 80
        const val MAX_TEXT = 240
    }
}
