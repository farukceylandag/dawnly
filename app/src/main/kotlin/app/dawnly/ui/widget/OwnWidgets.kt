package app.dawnly.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import app.dawnly.R
import app.dawnly.data.UserStore
import app.dawnly.data.WidgetStore
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

/** The widgets the owner fills in: a picture, the days to a date, a short list. */
abstract class OwnWidget : AppWidgetProvider() {
    abstract fun views(
        context: Context,
        id: Int,
    ): RemoteViews

    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) = ids.forEach { manager.updateAppWidget(it, views(context, it)) }

    override fun onDeleted(
        context: Context,
        ids: IntArray,
    ) = ids.forEach(WidgetStore(context)::forget)

    /** A tap that opens this widget's own page to fill it in again. */
    protected fun setup(
        context: Context,
        id: Int,
    ): PendingIntent {
        val intent =
            Intent(context, WidgetSetupActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                // Only the address tells two widgets' intents apart.
                .setData(Uri.parse("widget://$id"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        return PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            listOf(PhotoWidget(), CountdownWidget(), TodoWidget()).forEach { widget ->
                val ids = manager.getAppWidgetIds(ComponentName(context, widget.javaClass))
                widget.onUpdate(context, manager, ids)
            }
        }
    }
}

class PhotoWidget : OwnWidget() {
    override fun views(
        context: Context,
        id: Int,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_photo)
        views.setInt(R.id.photo_ground, "setBackgroundResource", UserStore(context).widgetGround)
        val picture = BitmapFactory.decodeFile(WidgetStore(context).photo(id).path)
        views.setImageViewBitmap(R.id.photo, picture)
        views.setViewVisibility(R.id.photo_hint, if (picture == null) View.VISIBLE else View.GONE)
        views.setOnClickPendingIntent(R.id.photo_ground, setup(context, id))
        return views
    }
}

class CountdownWidget : OwnWidget() {
    override fun views(
        context: Context,
        id: Int,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_countdown)
        views.setInt(R.id.countdown, "setBackgroundResource", UserStore(context).widgetGround)
        val kept = WidgetStore(context).countdown(id)
        if (kept != null) {
            val (title, date) = kept
            val days = ChronoUnit.DAYS.between(LocalDate.now(), date)
            views.setTextViewText(R.id.days, "${kotlin.math.abs(days)}")
            val written = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
            views.setTextViewText(R.id.title, title.ifEmpty { written })
            val said = if (days < 0) R.string.days_since else R.string.days_left
            views.setTextViewText(R.id.said, context.getString(said))
        }
        views.setOnClickPendingIntent(R.id.countdown, setup(context, id))
        return views
    }
}

class TodoWidget : OwnWidget() {
    override fun views(
        context: Context,
        id: Int,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_todo)
        views.setInt(R.id.todo, "setBackgroundResource", UserStore(context).widgetGround)
        views.removeAllViews(R.id.items)
        val items = WidgetStore(context).todo(id)
        items.take(ROWS).forEachIndexed { at, words ->
            val row = RemoteViews(context.packageName, R.layout.widget_todo_row)
            row.setTextViewText(R.id.item, words)
            val done =
                Intent(context, TodoWidget::class.java)
                    .setAction(DONE)
                    .setData(Uri.parse("todo://$id/$at/${words.hashCode()}"))
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(EXTRA_AT, at)
                    .putExtra(EXTRA_WORDS, words)
            row.setOnClickPendingIntent(
                R.id.item,
                PendingIntent.getBroadcast(context, 0, done, PendingIntent.FLAG_IMMUTABLE),
            )
            views.addView(R.id.items, row)
        }
        views.setOnClickPendingIntent(R.id.heading, setup(context, id))
        return views
    }

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != DONE) return super.onReceive(context, intent)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        val at = intent.getIntExtra(EXTRA_AT, -1)
        val store = WidgetStore(context)
        val items = store.todo(id)
        // A second tap, or one on an old picture, must not take the thing that moved up.
        // Nor, right after a tick, the one that has just taken its place under the finger.
        val now = SystemClock.elapsedRealtime()
        val settled = now - (ticked[id] ?: -SETTLE_MILLIS) >= SETTLE_MILLIS
        if (settled && items.getOrNull(at) == intent.getStringExtra(EXTRA_WORDS)) {
            ticked[id] = now
            store.keepTodo(id, items.filterIndexed { index, _ -> index != at })
        }
        AppWidgetManager.getInstance(context).updateAppWidget(id, views(context, id))
    }

    private companion object {
        const val DONE = "app.dawnly.TODO_DONE"
        const val EXTRA_AT = "at"
        const val EXTRA_WORDS = "words"
        const val ROWS = 6
        const val SETTLE_MILLIS = 800L

        /** When each list was last ticked; two taps come close enough to find the process still alive. */
        val ticked = HashMap<Int, Long>()
    }
}
