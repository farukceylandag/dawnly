package app.dawnly.ui.home

import android.app.Activity
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.Process
import android.text.Editable
import android.text.TextWatcher
import android.widget.LinearLayout
import app.dawnly.R
import app.dawnly.data.UserStore
import app.dawnly.ui.Style
import app.dawnly.ui.showScreen
import app.dawnly.ui.showSheet

/** Every app, with search. A held app can be hidden; typing its name still finds it. */
class DrawerActivity : Activity() {
    private val style by lazy { Style(this) }
    private val user by lazy { UserStore(this) }
    private val launcher by lazy { getSystemService(LauncherApps::class.java) }
    private lateinit var grid: LinearLayout
    private lateinit var installed: List<Pair<LauncherActivityInfo, String>>
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screen = showScreen(style)
        val search = style.field(getString(R.string.search_apps), maxLines = 1)
        screen.addView(search)
        grid = style.column()
        screen.addView(grid, style.below(8))
        search.addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(
                    text: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) = Unit

                override fun onTextChanged(
                    text: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int,
                ) {
                    query = text.toString().trim()
                    show()
                }

                override fun afterTextChanged(text: Editable?) = Unit
            },
        )
    }

    /** Apps come and go while we are away. */
    override fun onResume() {
        super.onResume()
        // ponytail: this profile only, and icons load on the main thread; move both off if a phone needs it
        installed =
            launcher
                .getActivityList(null, Process.myUserHandle())
                .map { it to it.label.toString() }
                .sortedBy { it.second.lowercase() }
        show()
    }

    private fun show() {
        grid.removeAllViews()
        val hidden = user.hiddenFromDrawer
        val found =
            installed.filter { (app, name) ->
                if (query.isEmpty()) {
                    app.componentName.flattenToString() !in hidden
                } else {
                    name.contains(
                        query,
                        ignoreCase = true,
                    )
                }
            }
        // As many as fit side by side, so that the icons sit close at any width.
        val columns = (resources.configuration.screenWidthDp / CELL_DP).coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        found.chunked(columns).forEach { apps ->
            val line = style.row()
            apps.forEach { (app, name) -> line.addView(cell(app, name), style.filling()) }
            repeat(columns - apps.size) { line.addView(style.column(), style.filling()) }
            grid.addView(line, style.below(12))
        }
    }

    private fun cell(
        app: LauncherActivityInfo,
        name: String,
    ) = style
        .appCell(name, app.getBadgedIcon(0)) {
            launcher.startMainActivity(app.componentName, app.user, null, null)
        }.apply {
            setOnLongClickListener {
                showActions(app, name)
                true
            }
        }

    private fun showActions(
        app: LauncherActivityInfo,
        name: String,
    ) {
        val id = app.componentName.flattenToString()
        showSheet(style, name) { body, close ->
            val info =
                style.link(getString(R.string.app_info)) {
                    close()
                    launcher.startAppDetailsActivity(app.componentName, app.user, null, null)
                }
            body.addView(info, style.below(12))
            val hidden = id in user.hiddenFromDrawer
            val toggle =
                style.link(getString(if (hidden) R.string.show_app else R.string.hide_app)) {
                    user.hiddenFromDrawer = if (hidden) user.hiddenFromDrawer - id else user.hiddenFromDrawer + id
                    close()
                    show()
                }
            body.addView(toggle, style.below(8))
        }
    }

    private companion object {
        const val CELL_DP = 80
        const val MIN_COLUMNS = 4
        const val MAX_COLUMNS = 6
    }
}
