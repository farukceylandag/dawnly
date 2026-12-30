package app.dawnly.ui.home

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.View
import android.widget.Toast
import app.dawnly.R
import app.dawnly.core.Grid
import app.dawnly.data.UserStore
import app.dawnly.ui.Style
import app.dawnly.ui.showSheet
import kotlin.math.ceil

/** Other apps' widgets on the home pages: picking one, the phone's consent, its own setup. */
class Widgets(
    private val activity: Activity,
    private val style: Style,
    private val added: (id: Int, width: Int, height: Int) -> Unit,
) {
    private val manager = AppWidgetManager.getInstance(activity)
    private val host = AppWidgetHost(activity.applicationContext, HOST)

    private val user = UserStore(activity)

    /** Kept on disk: the app may be closed while the phone's screens are in front. */
    private var pending
        get() = user.pendingWidget
        set(value) {
            user.pendingWidget = value
        }

    fun start() = host.startListening()

    fun stop() = host.stopListening()

    /** Still ours, even while its app is updating and cannot draw it. */
    fun exists(id: Int) = id in host.appWidgetIds

    /** Gives back the numbers of widgets that are no longer anywhere. */
    fun keepOnly(ids: Set<Int>) =
        host.appWidgetIds.filter { it !in ids && it != pending && it != user.pinWidget }.forEach(
            host::deleteAppWidgetId,
        )

    fun name(id: Int): String = manager.getAppWidgetInfo(id)?.loadLabel(activity.packageManager).orEmpty()

    fun delete(id: Int) = host.deleteAppWidgetId(id)

    fun view(id: Int): View? {
        val info = manager.getAppWidgetInfo(id) ?: return null
        return host.createView(activity.applicationContext, id, info)
    }

    /** A widget draws itself for the room it is told it has. */
    fun resize(
        id: Int,
        widthPx: Int,
        heightPx: Int,
    ) {
        val density = activity.resources.displayMetrics.density
        val width = (widthPx / density).toInt()
        val height = (heightPx / density).toInt()
        val now = manager.getAppWidgetOptions(id)
        if (now.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) == width &&
            now.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) == height
        ) {
            return
        }
        manager.updateAppWidgetOptions(
            id,
            Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
            },
        )
    }

    /** Every widget the phone offers, a pane for each app. Dawnly's own come first. */
    fun pick() =
        activity.showSheet(style, activity.getString(R.string.add_widget)) { body, close ->
            val packages = activity.packageManager
            manager.installedProviders
                .groupBy { it.provider.packageName }
                .map { (owner, offered) -> Triple(owner, appName(packages, offered.first()), offered) }
                .sortedWith(compareBy({ it.first != activity.packageName }, { it.second.lowercase() }))
                .forEach { (owner, app, offered) ->
                    val picture = runCatching { packages.getApplicationIcon(owner) }.getOrNull()
                    val pane = style.pane()
                    offered
                        .map { it to it.loadLabel(packages) }
                        .sortedBy { it.second.lowercase() }
                        .forEach { (info, name) ->
                            val row =
                                style.link(name, picture = picture) {
                                    close()
                                    add(info.provider)
                                }
                            with(style) { pane.row(row) }
                        }
                    body.addView(style.text(app, Style.Text.CAPTION, tint = style.muted), style.below(8))
                    body.addView(pane, style.below(8))
                }
        }

    private fun appName(
        packages: PackageManager,
        info: AppWidgetProviderInfo,
    ): String =
        try {
            packages.getApplicationInfo(info.provider.packageName, 0).loadLabel(packages).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            info.provider.packageName
        }

    private fun add(provider: ComponentName) {
        pending = host.allocateAppWidgetId()
        if (manager.bindAppWidgetIdIfAllowed(pending, provider)) {
            configure()
            return
        }
        // Only the user can let a home screen show other apps' widgets: the phone asks them.
        val consent =
            Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
        try {
            activity.startActivityForResult(consent, CONSENT)
        } catch (_: ActivityNotFoundException) {
            give()
        }
    }

    /** True if what a placed widget shows can be chosen again. */
    fun canEdit(id: Int): Boolean {
        val info = manager.getAppWidgetInfo(id) ?: return false
        val again = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
        return info.configure != null && (again || info.provider.packageName == activity.packageName)
    }

    fun edit(id: Int) {
        try {
            host.startAppWidgetConfigureActivityForResult(activity, id, 0, EDIT, null)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.app_refused, Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
            Toast.makeText(activity, R.string.app_refused, Toast.LENGTH_LONG).show()
        }
    }

    private fun configure() {
        val info = manager.getAppWidgetInfo(pending) ?: return give()
        val optional = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure == null || optional) return finish()
        try {
            host.startAppWidgetConfigureActivityForResult(activity, pending, 0, CONFIGURE, null)
        } catch (_: ActivityNotFoundException) {
            give()
        } catch (_: SecurityException) {
            give()
        }
    }

    fun onResult(
        request: Int,
        result: Int,
    ) {
        if (request != CONSENT && request != CONFIGURE) return
        when {
            result != Activity.RESULT_OK -> give(quietly = true)
            request == CONSENT -> configure()
            else -> finish()
        }
    }

    private fun finish() {
        val info = manager.getAppWidgetInfo(pending) ?: return give()
        val (width, height) = cells(info, activity.resources.displayMetrics)
        added(pending, width, height)
        pending = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    /** Gives back the number that was set aside. */
    private fun give(quietly: Boolean = false) {
        if (pending != AppWidgetManager.INVALID_APPWIDGET_ID) host.deleteAppWidgetId(pending)
        pending = AppWidgetManager.INVALID_APPWIDGET_ID
        if (!quietly) Toast.makeText(activity, R.string.app_refused, Toast.LENGTH_LONG).show()
    }

    companion object {
        /** The cells a widget asks for; an old one only says how large it is. */
        fun cells(
            info: AppWidgetProviderInfo,
            metrics: DisplayMetrics,
        ): Pair<Int, Int> {
            val cellWidth = metrics.widthPixels / Grid.columns
            val cellHeight = CellGrid.CELL_DP * metrics.density
            val wide = info.targetCellWidth.takeIf { it > 0 } ?: ceil(info.minWidth / cellWidth.toFloat()).toInt()
            val high = info.targetCellHeight.takeIf { it > 0 } ?: ceil(info.minHeight / cellHeight).toInt()
            return wide.coerceIn(1, Grid.columns) to high.coerceIn(1, Grid.ROWS)
        }

        const val HOST = 1
        private const val CONSENT = 10
        private const val CONFIGURE = 11
        private const val EDIT = 12
    }
}
