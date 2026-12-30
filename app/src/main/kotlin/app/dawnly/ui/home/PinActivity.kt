package app.dawnly.ui.home

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import app.dawnly.R
import app.dawnly.core.Grid
import app.dawnly.core.Item
import app.dawnly.core.place
import app.dawnly.data.UserStore
import app.dawnly.ui.Style
import app.dawnly.ui.showSheet

/** Another app asks to put a shortcut or a widget on the home screen: the owner says yes or no. */
class PinActivity : Activity() {
    private val style by lazy { Style(this) }

    /** The number set aside for a widget while the phone asks whether it may be shown here. */
    private var pending = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = getSystemService(LauncherApps::class.java).getPinItemRequest(intent)
        pending = savedInstanceState?.getInt(PENDING, pending) ?: pending
        // The phone's question is in front; this comes back with the answer.
        if (pending != AppWidgetManager.INVALID_APPWIDGET_ID) return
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
        // Closing the sheet any way leaves this see-through screen with nothing to do.
        showSheet(style, name, ::finish) { body, close ->
            val yes =
                style.button(getString(R.string.add_to_home), drawable = R.drawable.ic_check) {
                    add(request)
                    // While the phone is asking, the sheet stays: closing it would end this screen.
                    if (pending == AppWidgetManager.INVALID_APPWIDGET_ID) close()
                }
            body.addView(yes, style.below(16))
            val no = style.button(getString(R.string.cancel), primary = false) { close() }
            body.addView(no, style.below(4))
        }
    }

    private fun add(request: LauncherApps.PinItemRequest) {
        if (!request.isValid) return
        if (request.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
            val shortcut = request.shortcutInfo ?: return refused()
            if (!request.accept()) return refused()
            return place(Item(0, 0, 0, listOf(Launchables.shortcutId(this, shortcut))))
        }
        val info = request.getAppWidgetProviderInfo(this) ?: return refused()
        val id = host().allocateAppWidgetId()
        // Accepting does not tie the widget to its number; that is done first, with the owner's leave.
        if (AppWidgetManager.getInstance(this).bindAppWidgetIdIfAllowed(id, info.provider)) return accept(request, id)
        pending = id
        val consent =
            Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
        try {
            startActivityForResult(consent, CONSENT)
        } catch (_: ActivityNotFoundException) {
            giveBack()
            refused()
        }
    }

    /** The answer to the phone's question about showing the widget. */
    @Deprecated("The platform has no other way to hear it without a library")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        val request = getSystemService(LauncherApps::class.java).getPinItemRequest(intent)
        if (resultCode == RESULT_OK && request?.isValid == true) accept(request, pending) else giveBack()
        pending = AppWidgetManager.INVALID_APPWIDGET_ID
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PENDING, pending)
    }

    private fun accept(
        request: LauncherApps.PinItemRequest,
        id: Int,
    ) {
        val info = request.getAppWidgetProviderInfo(this)
        val options = Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id) }
        if (info == null || !request.accept(options)) {
            host().deleteAppWidgetId(id)
            return refused()
        }
        val width = info.targetCellWidth.coerceIn(2, Grid.columns)
        val height = info.targetCellHeight.coerceIn(1, Grid.ROWS)
        place(Item(0, 0, 0, widget = id, width = width, height = height))
    }

    private fun place(item: Item) {
        val user = UserStore(this)
        // Old pages are cleared first, or the move to the app list would take this with them.
        user.dropArranged()
        user.home = user.home.orEmpty().place(item)
    }

    private fun host() = AppWidgetHost(applicationContext, Widgets.HOST)

    private fun giveBack() = host().deleteAppWidgetId(pending)

    private fun refused() = Toast.makeText(this, R.string.app_refused, Toast.LENGTH_LONG).show()

    private companion object {
        const val CONSENT = 1
        const val PENDING = "pending"
    }
}
