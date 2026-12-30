package app.dawnly.ui.home

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import app.dawnly.R
import app.dawnly.core.Item
import app.dawnly.core.PAGE_COLUMNS
import app.dawnly.core.PAGE_ROWS
import app.dawnly.core.place
import app.dawnly.data.UserStore
import app.dawnly.ui.Style
import app.dawnly.ui.showSheet

/** Another app asks to put a shortcut or a widget on the home screen: the owner says yes or no. */
class PinActivity : Activity() {
    private val style by lazy { Style(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = getSystemService(LauncherApps::class.java).getPinItemRequest(intent)
        val name =
            when (request?.requestType) {
                LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT -> {
                    request.shortcutInfo?.shortLabel
                }

                LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET -> {
                    request.getAppWidgetProviderInfo(this)?.loadLabel(packageManager)
                }

                else -> {
                    null
                }
            }
        if (request == null || name == null || !request.isValid) return finish()
        showSheet(style, name) { body, close ->
            val yes =
                style.button(getString(R.string.add_to_home), drawable = R.drawable.ic_check) {
                    if (!add(request)) Toast.makeText(this, R.string.app_refused, Toast.LENGTH_LONG).show()
                    close()
                    finish()
                }
            body.addView(yes, style.below(16))
            val no =
                style.button(getString(R.string.cancel), primary = false) {
                    close()
                    finish()
                }
            body.addView(no, style.below(4))
        }
    }

    private fun add(request: LauncherApps.PinItemRequest): Boolean {
        if (!request.isValid) return false
        val user = UserStore(this)
        val item =
            if (request.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
                val shortcut = request.shortcutInfo ?: return false
                if (!request.accept()) return false
                Item(0, 0, 0, listOf(Launchables.shortcutId(shortcut)))
            } else {
                val info = request.getAppWidgetProviderInfo(this) ?: return false
                val host = AppWidgetHost(applicationContext, Widgets.HOST)
                val id = host.allocateAppWidgetId()
                val options = Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id) }
                if (!request.accept(options)) {
                    host.deleteAppWidgetId(id)
                    return false
                }
                val width = info.targetCellWidth.coerceIn(2, PAGE_COLUMNS)
                val height = info.targetCellHeight.coerceIn(1, PAGE_ROWS)
                Item(0, 0, 0, widget = id, width = width, height = height)
            }
        // Pages not laid out yet would be replaced by the first arrangement, so there is nothing to add to.
        val pages = user.home ?: return false
        user.home = pages.place(item)
        return true
    }
}
