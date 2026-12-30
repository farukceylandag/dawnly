package app.dawnly.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.provider.CalendarContract
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import app.dawnly.R
import app.dawnly.notify.NowPlaying
import app.dawnly.ui.home.HomeActivity
import app.dawnly.ui.home.Today
import app.dawnly.ui.home.Weather
import app.dawnly.ui.label
import java.text.NumberFormat
import java.util.Date

/** One thing each: a small name, the thing itself large, a line under it. */
abstract class StatWidget : AppWidgetProvider() {
    protected class Face(
        val name: CharSequence,
        val value: CharSequence,
        val line: CharSequence = "",
        val tap: PendingIntent? = null,
        val button: Pair<Int, PendingIntent>? = null,
    )

    protected abstract fun face(context: Context): Face

    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) {
        val face = face(context)
        val views = RemoteViews(context.packageName, R.layout.widget_stat)
        views.setTextViewText(R.id.name, face.name)
        views.setTextViewText(R.id.value, face.value)
        views.setTextViewText(R.id.line, face.line)
        views.setViewVisibility(R.id.line, if (face.line.isEmpty()) View.GONE else View.VISIBLE)
        face.tap?.let { views.setOnClickPendingIntent(R.id.stat, it) }
        views.setViewVisibility(R.id.button, if (face.button == null) View.GONE else View.VISIBLE)
        face.button?.let { (picture, press) ->
            views.setImageViewResource(R.id.button, picture)
            views.setOnClickPendingIntent(R.id.button, press)
        }
        manager.updateAppWidget(ids, views)
    }

    protected fun open(
        context: Context,
        intent: Intent,
    ): PendingIntent =
        PendingIntent.getActivity(
            context,
            javaClass.name.hashCode(),
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    protected fun home(context: Context) = open(context, Intent(context, HomeActivity::class.java))
}

class NextWidget : StatWidget() {
    override fun face(context: Context): Face {
        val name = context.getString(R.string.next_event)
        val today = Today(context)
        if (!today.calendarAllowed) return Face(name, context.getString(R.string.allow_calendar), tap = home(context))
        val event = today.nextEvent()
        val value = event?.title ?: context.getString(R.string.nothing_else_today)
        val time = event?.let { DateFormat.getTimeFormat(context).format(Date(it.begin)) }.orEmpty()
        val day =
            CalendarContract.CONTENT_URI
                .buildUpon()
                .appendPath("time")
                .appendPath((event?.begin ?: System.currentTimeMillis()).toString())
                .build()
        return Face(name, value, time, open(context, Intent(Intent.ACTION_VIEW, day)))
    }
}

class BatteryWidget : StatWidget() {
    override fun face(context: Context): Face {
        val charging = context.getSystemService(BatteryManager::class.java).isCharging
        return Face(
            context.getString(R.string.battery_label),
            NumberFormat.getPercentInstance().format(Today(context).battery() / 100.0),
            if (charging) context.getString(R.string.charging) else "",
            open(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY)),
        )
    }
}

class WeatherWidget : StatWidget() {
    override fun face(context: Context): Face {
        val name = context.getString(R.string.weather)
        // The home screen asks for the weather; this shows what it last heard.
        val now = Weather(context).last() ?: return Face(name, "–", tap = home(context))
        val degrees = NumberFormat.getIntegerInstance().format(now.degrees)
        val sky = context.getString(now.sky.label).replaceFirstChar(Char::titlecase)
        return Face(name, "$degrees°", sky, home(context))
    }
}

class MusicWidget : StatWidget() {
    override fun face(context: Context): Face {
        val name = context.getString(R.string.music)
        val track = NowPlaying(context).track() ?: return Face(name, context.getString(R.string.nothing_playing))
        val press =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, MusicWidget::class.java).setAction(TOGGLE).setData(Uri.parse("dawnly:toggle")),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val picture = if (track.playing) R.drawable.ic_pause else R.drawable.ic_play
        return Face(name, track.title, track.artist, track.player, picture to press)
    }

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action == TOGGLE) NowPlaying(context).playOrPause() else super.onReceive(context, intent)
    }

    private companion object {
        const val TOGGLE = "app.dawnly.TOGGLE"
    }
}

object StatWidgets {
    /** Draws every one that is placed somewhere. */
    fun update(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        listOf(NextWidget(), BatteryWidget(), WeatherWidget(), MusicWidget()).forEach { widget ->
            val ids = manager.getAppWidgetIds(ComponentName(context, widget.javaClass))
            if (ids.isNotEmpty()) widget.onUpdate(context, manager, ids)
        }
    }
}
