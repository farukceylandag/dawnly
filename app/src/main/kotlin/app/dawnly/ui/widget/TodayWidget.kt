package app.dawnly.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.RemoteViews
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.data.Card
import app.dawnly.data.CardStore
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.CardViews
import app.dawnly.ui.panel.PanelActivity
import app.dawnly.ui.today.TodayActivity

/** The newest cards and two ways to ask, on any home screen. Sums stay hidden here. */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) = manager.updateAppWidget(ids, views(context))

    companion object {
        fun update(context: Context) {
            val manager = context.getSystemService(AppWidgetManager::class.java) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context))
        }

        private class Row(
            val box: Int,
            val icon: Int,
            val title: Int,
            val text: Int,
        )

        private val ROWS =
            listOf(
                Row(R.id.card1, R.id.icon1, R.id.title1, R.id.text1),
                Row(R.id.card2, R.id.icon2, R.id.title2, R.id.text2),
                Row(R.id.card3, R.id.icon3, R.id.title3, R.id.text3),
            )
        private const val ICON_PX = 96

        private fun views(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_today)
            views.setInt(R.id.today, "setBackgroundResource", UserStore(context).widgetGround)
            val stored = CardStore(context).load()
            val cards = stored.filter(UserStore(context)::shows)
            val allowed = DawnlyListener.isAllowed(context)
            val count = if (!allowed || cards.isEmpty()) "" else newCount(context, cards.size)
            views.setTextViewText(R.id.count, count)

            // With nothing to list, one line in place of the three cards says why.
            val why =
                when {
                    !allowed -> R.string.allow_notifications
                    stored.isNotEmpty() -> R.string.all_hidden
                    else -> R.string.no_cards
                }
            val empty = !allowed || cards.isEmpty()
            views.setTextViewText(R.id.empty, context.getString(why))
            views.setViewVisibility(R.id.empty, if (empty) View.VISIBLE else View.GONE)

            val apps = AiApps(context)
            ROWS.forEachIndexed { place, row ->
                val card = cards.getOrNull(place)?.takeIf { !empty }
                val spare = if (empty) View.GONE else View.INVISIBLE
                views.setViewVisibility(row.box, if (card == null) spare else View.VISIBLE)
                if (card != null) fill(context, views, row, card, apps)
            }

            val today = open(context, 0, Intent(context, TodayActivity::class.java))
            listOf(R.id.header, R.id.empty, R.id.card1, R.id.card2, R.id.card3).forEach {
                views.setOnClickPendingIntent(it, today)
            }
            // A fresh sheet each time, so that Talk is not lost on one that is already open.
            val panel = Intent(context, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
            views.setOnClickPendingIntent(R.id.ask, open(context, 1, panel))
            val talk = Intent(panel).putExtra(PanelActivity.EXTRA_TALK, true)
            views.setOnClickPendingIntent(R.id.talk, open(context, 2, talk))
            return views
        }

        private fun newCount(
            context: Context,
            size: Int,
        ) = context.resources.getQuantityString(R.plurals.widget_new, size, size)

        private fun fill(
            context: Context,
            views: RemoteViews,
            row: Row,
            card: Card,
            apps: AiApps,
        ) {
            val shown = CardViews.masked(card)
            views.setTextViewText(row.title, shown.title)
            views.setTextViewText(row.text, shown.text)
            val icon = apps.icon(card.packageName) ?: context.getDrawable(R.drawable.ic_logo)
            icon?.let { views.setImageViewBitmap(row.icon, bitmap(it)) }
        }

        private fun bitmap(icon: Drawable): Bitmap {
            val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
            icon.setBounds(0, 0, ICON_PX, ICON_PX)
            icon.draw(Canvas(bitmap))
            return bitmap
        }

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
    }
}
