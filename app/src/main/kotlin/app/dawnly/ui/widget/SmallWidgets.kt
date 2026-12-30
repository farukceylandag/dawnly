package app.dawnly.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.widget.RemoteViews
import app.dawnly.R
import app.dawnly.data.UserStore
import app.dawnly.ui.panel.PanelActivity
import java.util.Locale

/** One bar to ask from: the text opens the sheet, the mic starts listening. */
class AskWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_ask)
        val panel = Intent(context, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
        views.setInt(R.id.ask, "setBackgroundResource", UserStore(context).widgetGround)
        views.setOnClickPendingIntent(R.id.ask, open(context, REQUEST_ASK, panel))
        val talk = Intent(panel).putExtra(PanelActivity.EXTRA_TALK, true)
        views.setOnClickPendingIntent(R.id.talk, open(context, REQUEST_TALK, talk))
        manager.updateAppWidget(ids, views)
    }
}

/** The time and the date. The system keeps both running; a tap shows the alarms. */
class ClockWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_clock)
        val date = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd")
        views.setInt(R.id.clock, "setBackgroundResource", UserStore(context).widgetGround)
        views.setCharSequence(R.id.date, "setFormat12Hour", date)
        views.setCharSequence(R.id.date, "setFormat24Hour", date)
        views.setOnClickPendingIntent(R.id.clock, open(context, REQUEST_ALARMS, Intent(AlarmClock.ACTION_SHOW_ALARMS)))
        manager.updateAppWidget(ids, views)
    }
}

// Numbers apart from the Today widget's, so that no intent replaces another.
private const val REQUEST_ASK = 10
private const val REQUEST_TALK = 11
private const val REQUEST_ALARMS = 12

private fun open(
    context: Context,
    request: Int,
    intent: Intent,
) = PendingIntent.getActivity(
    context,
    request,
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)
