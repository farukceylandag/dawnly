package app.dawnly.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.net.Uri
import android.os.BatteryManager
import android.provider.CalendarContract
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import app.dawnly.R
import app.dawnly.core.Sky
import app.dawnly.data.UserStore
import app.dawnly.notify.NowPlaying
import app.dawnly.ui.home.HomeActivity
import app.dawnly.ui.home.Today
import app.dawnly.ui.home.Weather
import app.dawnly.ui.label
import java.text.NumberFormat
import java.util.Date

/** One thing each: a glyph that moves with it, its name, the thing itself large and a line under it. */
abstract class StatWidget : AppWidgetProvider() {
    protected class Face(
        val name: CharSequence,
        /** More than one picture is played as a loop. */
        val glyph: List<Int>,
        val value: CharSequence,
        val line: CharSequence = "",
        val tap: PendingIntent? = null,
        val button: Pair<Int, PendingIntent>? = null,
        val level: Int? = null,
        val art: Bitmap? = null,
        /** How large the value is written: a figure big, words smaller. */
        val size: Float = FIGURE_SP,
    )

    protected abstract fun face(context: Context): Face

    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) {
        val face = face(context)
        val views = RemoteViews(context.packageName, R.layout.widget_stat)
        views.setInt(R.id.stat, "setBackgroundResource", UserStore(context).widgetGround)
        views.removeAllViews(R.id.icon)
        face.glyph.forEach { picture ->
            val frame = RemoteViews(context.packageName, R.layout.widget_frame)
            frame.setImageViewResource(R.id.frame, picture)
            views.addView(R.id.icon, frame)
        }
        // A cover fills the widget, dimmed so that white words read on any picture.
        val covered = face.art != null
        views.setViewVisibility(R.id.icon, if (covered) View.GONE else View.VISIBLE)
        views.setViewVisibility(R.id.art, if (covered) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.scrim, if (covered) View.VISIBLE else View.GONE)
        views.setImageViewBitmap(R.id.art, face.art)
        listOf(R.id.name to R.color.muted, R.id.value to R.color.ink, R.id.line to R.color.muted)
            .forEach { (id, usual) ->
                views.setTextColor(id, context.getColor(if (covered) R.color.on_solid else usual))
            }
        val ring = if (face.level == null) View.GONE else View.VISIBLE
        views.setViewVisibility(R.id.ring, ring)
        views.setViewVisibility(R.id.ringValue, ring)
        face.level?.let {
            views.setProgressBar(R.id.ring, FULL, it, false)
            views.setTextViewText(R.id.ringValue, face.value)
        }
        views.setTextViewText(R.id.name, face.name)
        views.setTextViewText(R.id.value, face.value)
        views.setViewVisibility(R.id.value, if (face.level == null) View.VISIBLE else View.GONE)
        views.setTextViewTextSize(R.id.value, TypedValue.COMPLEX_UNIT_SP, face.size)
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

    protected companion object {
        const val FIGURE_SP = 48f
        const val WORDS_SP = 20f
        private const val FULL = 100
    }
}

class NextWidget : StatWidget() {
    override fun face(context: Context): Face {
        val name = context.getString(R.string.next_event)
        val glyph = listOf(R.drawable.ic_calendar)
        val today = Today(context)
        if (!today.calendarAllowed) {
            return Face(
                name,
                glyph,
                context.getString(R.string.allow_calendar),
                tap = home(context),
                size = WORDS_SP,
            )
        }
        val event = today.nextEvent()
        val time = event?.let { DateFormat.getTimeFormat(context).format(Date(it.begin)) }
        val day =
            CalendarContract.CONTENT_URI
                .buildUpon()
                .appendPath("time")
                .appendPath((event?.begin ?: System.currentTimeMillis()).toString())
                .build()
        // With nothing left the day of the month stands large instead.
        return Face(
            name,
            glyph,
            time ?: DateFormat.format("d", System.currentTimeMillis()),
            event?.title ?: context.getString(R.string.nothing_else_today),
            open(context, Intent(Intent.ACTION_VIEW, day)),
        )
    }
}

class BatteryWidget : StatWidget() {
    override fun face(context: Context): Face {
        // BatteryManager.isCharging waits for the level to rise; the sticky broadcast knows at once.
        val last = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val charging = last?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_CHARGING
        val percent = Today(context).battery()
        return Face(
            context.getString(R.string.battery_label),
            if (charging) listOf(R.drawable.ic_bolt_a, R.drawable.ic_bolt_b) else listOf(R.drawable.ic_battery),
            NumberFormat.getPercentInstance().format(percent / 100.0),
            if (charging) context.getString(R.string.charging) else "",
            open(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY)),
            level = percent,
        )
    }
}

/** The drawings of each kind of weather, to be shown in turn. */
val Sky.frames: List<Int>
    get() =
        when (this) {
            Sky.CLEAR -> listOf(R.drawable.ic_sun_a, R.drawable.ic_sun_b)
            Sky.CLOUDY -> listOf(R.drawable.ic_cloud_a, R.drawable.ic_cloud_b)
            Sky.FOG -> listOf(R.drawable.ic_fog_a, R.drawable.ic_fog_b)
            Sky.RAIN -> listOf(R.drawable.ic_rain_a, R.drawable.ic_rain_b, R.drawable.ic_rain_c)
            Sky.SNOW -> listOf(R.drawable.ic_snow_a, R.drawable.ic_snow_b, R.drawable.ic_snow_c)
            Sky.STORM -> listOf(R.drawable.ic_storm_a, R.drawable.ic_storm_b)
        }

class WeatherWidget : StatWidget() {
    override fun face(context: Context): Face {
        val name = context.getString(R.string.weather)
        // The home screen asks for the weather; this shows what it last heard.
        val now = Weather(context).last() ?: return Face(name, Sky.CLOUDY.frames, "–", tap = home(context))
        val degrees = NumberFormat.getIntegerInstance().format(now.degrees)
        val sky = context.getString(now.sky.label).replaceFirstChar(Char::titlecase)
        return Face(name, now.sky.frames, "$degrees°", sky, home(context))
    }
}

class MusicWidget : StatWidget() {
    override fun face(context: Context): Face {
        val name = context.getString(R.string.music)
        val still = listOf(R.drawable.ic_bars_a)
        val track =
            NowPlaying(context).track()
                ?: return Face(name, still, context.getString(R.string.nothing_playing), size = WORDS_SP)
        val press =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, MusicWidget::class.java).setAction(TOGGLE).setData(Uri.parse("dawnly:toggle")),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val picture = if (track.playing) R.drawable.ic_pause else R.drawable.ic_play
        val bars =
            if (track.playing) listOf(R.drawable.ic_bars_a, R.drawable.ic_bars_b, R.drawable.ic_bars_c) else still
        return Face(
            name,
            bars,
            track.title,
            track.artist,
            track.player,
            picture to press,
            art = track.art,
            size = WORDS_SP,
        )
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
        val all =
            listOf(NextWidget(), BatteryWidget(), WeatherWidget(), MusicWidget(), AskWidget(), ClockWidget())
        all.forEach { widget ->
            val ids = manager.getAppWidgetIds(ComponentName(context, widget.javaClass))
            if (ids.isNotEmpty()) widget.onUpdate(context, manager, ids)
        }
        OwnWidget.update(context)
    }
}
