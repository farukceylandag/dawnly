package app.dawnly.ui.home

import android.Manifest
import android.app.AlarmManager
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.provider.CalendarContract.Instances
import java.util.Calendar

/** What the phone itself knows about the rest of today. */
class Today(
    private val context: Context,
) {
    data class Event(
        val title: String,
        val begin: Long,
    )

    val calendarAllowed
        get() = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** The next timed event before midnight. */
    fun nextEvent(now: Long = System.currentTimeMillis()): Event? {
        if (!calendarAllowed) return null
        val midnight =
            Calendar.getInstance().run {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, getActualMaximum(Calendar.HOUR_OF_DAY))
                set(Calendar.MINUTE, getActualMaximum(Calendar.MINUTE))
                timeInMillis
            }
        val range =
            Instances.CONTENT_URI
                .buildUpon()
                .also { ContentUris.appendId(it, now) }
                .also { ContentUris.appendId(it, midnight) }
                .build()
        val columns = arrayOf(Instances.TITLE, Instances.BEGIN)
        val ahead = "${Instances.ALL_DAY} = 0 AND ${Instances.BEGIN} >= $now"
        return context.contentResolver.query(range, columns, ahead, null, Instances.BEGIN)?.use {
            if (it.moveToFirst()) Event(it.getString(0).orEmpty(), it.getLong(1)) else null
        }
    }

    fun alarm(): Long? = context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime

    fun battery() =
        context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    /** Whether text was copied a moment ago. Looks at the label only, so nothing is read. */
    fun justCopied(now: Long = System.currentTimeMillis()): Boolean {
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClipDescription ?: return false
        // Password managers mark what they copy: that is never shown.
        if (clip.extras?.getBoolean(SENSITIVE) == true) return false
        return clip.hasMimeType("text/*") && now - clip.timestamp < FRESH_MILLIS
    }

    /** Reading the text makes the phone say that it was read. */
    fun copiedText() =
        context
            .getSystemService(ClipboardManager::class.java)
            .primaryClip
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
            .orEmpty()

    private companion object {
        const val FRESH_MILLIS = 10 * 60 * 1000L

        /** `ClipDescription.EXTRA_IS_SENSITIVE`, which older phones ignore. */
        const val SENSITIVE = "android.content.extra.IS_SENSITIVE"
    }
}
