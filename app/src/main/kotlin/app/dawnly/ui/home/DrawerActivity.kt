package app.dawnly.ui.home

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Process
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.core.Shelf
import app.dawnly.core.Shelves
import app.dawnly.data.UserStore
import app.dawnly.ui.Style
import app.dawnly.ui.icon
import app.dawnly.ui.label
import app.dawnly.ui.open
import app.dawnly.ui.panel.PanelActivity
import app.dawnly.ui.showScreen
import app.dawnly.ui.showSheet
import java.text.Collator
import kotlin.math.abs

/**
 * Every app, on tabs by kind, with search across all of them. Swiping sideways changes the tab.
 * A held app can be moved to another tab or hidden; typing its name still finds it.
 */
class DrawerActivity : Activity() {
    private val style by lazy { Style(this) }
    private val user by lazy { UserStore(this) }
    private val shelves = Shelves()
    private val launcher by lazy { getSystemService(LauncherApps::class.java) }
    private val apps by lazy { AiApps(this) }
    private lateinit var assistants: LinearLayout
    private lateinit var grid: LinearLayout
    private lateinit var tabs: LinearLayout
    private lateinit var tabScroll: HorizontalScrollView
    private lateinit var installed: List<Pair<LauncherActivityInfo, String>>
    private var query = ""
    private lateinit var search: EditText
    private val icons = HashMap<String, Drawable>()

    /** Null shows every app. */
    private var shelf: Shelf? = null

    private val swipes by lazy {
        GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onFling(
                    down: MotionEvent?,
                    up: MotionEvent,
                    velocityX: Float,
                    velocityY: Float,
                ): Boolean {
                    if (down == null || query.isNotEmpty() || abs(velocityX) < 2 * abs(velocityY)) return false
                    if (abs(up.x - down.x) < style.dp(SWIPE_DP) ||
                        down.y < (tabScroll.parent as View).bottom
                    ) {
                        return false
                    }
                    val rtl = grid.layoutDirection == LinearLayout.LAYOUT_DIRECTION_RTL
                    step(if ((velocityX < 0) != rtl) 1 else -1)
                    return true
                }
            },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tabs = style.row()
        tabs.setPadding(style.dp(16), style.dp(8), style.dp(16), style.dp(4))
        tabScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        tabScroll.addView(tabs)

        search = style.field(getString(R.string.search_apps), maxLines = 1)
        val top = style.column()
        val title = style.text(getString(R.string.apps_title), Style.Text.DISPLAY, Style.Weight.STRONG)
        title.setPadding(style.dp(22), style.dp(18), style.dp(22), style.dp(4))
        top.addView(title)
        top.addView(tabScroll)
        val screen = showScreen(style, top, searchBar())
        assistants = style.row()
        assistants.background = style.glass(CARD_RADIUS)
        assistants.setPadding(style.dp(8), style.dp(12), style.dp(8), style.dp(10))
        screen.addView(assistants)
        grid = style.column()
        grid.background = style.glass(CARD_RADIUS)
        grid.setPadding(style.dp(8), style.dp(2), style.dp(8), style.dp(12))
        screen.addView(grid, style.below(10))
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

    /** At the thumb: type to find an app, or tap the mic to ask something instead. */
    private fun searchBar() =
        style.panelRow().apply {
            search.background = null
            addView(search, style.filling())
            val talk =
                style.iconButton(R.drawable.ic_mic, getString(R.string.widget_talk), style.accent, style.onAccent)
            talk.setOnClickListener {
                startActivity(
                    Intent(this@DrawerActivity, PanelActivity::class.java).putExtra(PanelActivity.EXTRA_TALK, true),
                )
            }
            addView(talk, LinearLayout.LayoutParams(style.dp(48), style.dp(48)))
        }

    /** The AI apps stay on top of every tab. */
    private fun showAssistants() {
        assistants.removeAllViews()
        apps.shown(apps.targets(false), user.chosenApps).take(ASSISTANTS).forEach { packageName ->
            val start = packageManager.getLaunchIntentForPackage(packageName) ?: return@forEach
            val cell = style.appCell(apps.name(packageName), apps.icon(packageName)) { open(start) }
            assistants.addView(cell, style.filling())
        }
        assistants.visibility = if (query.isEmpty() && assistants.childCount > 0) View.VISIBLE else View.GONE
    }

    /** Apps come and go while we are away. */
    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        // ponytail: this profile only, and icons load on the main thread; move both off if a phone needs it
        val order = Collator.getInstance(resources.configuration.locales[0])
        installed =
            launcher
                .getActivityList(null, Process.myUserHandle())
                .map { it to it.label.toString() }
                .sortedWith { a, b -> order.compare(a.second, b.second) }
        icons.clear()
        shelf = Shelf.entries.find { it.name == user.lastShelf } ?: occupied().firstOrNull()
        if (user.lastShelf == ALL) shelf = null
        show()
    }

    /** An app can be removed or updating between the list and the tap. */
    private fun launch(start: () -> Unit) {
        try {
            start()
        } catch (_: ActivityNotFoundException) {
            refused()
        } catch (_: SecurityException) {
            refused()
        }
    }

    private fun refused() {
        Toast.makeText(this, R.string.app_refused, Toast.LENGTH_LONG).show()
        load()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // What was a swipe must not also open the app it started on.
        if (swipes.onTouchEvent(event)) event.action = MotionEvent.ACTION_CANCEL
        return super.dispatchTouchEvent(event)
    }

    private fun id(app: LauncherActivityInfo) = app.componentName.flattenToString()

    private fun shelfFor(app: LauncherActivityInfo): Shelf {
        val moved = user.shelfOf[id(app)]
        return Shelf.entries.find { it.name == moved }
            ?: shelves.of(app.componentName.packageName, app.applicationInfo.category)
    }

    private fun shown() = installed.filter { id(it.first) !in user.hiddenFromDrawer }

    private fun occupied(): List<Shelf> {
        val used = shown().map { shelfFor(it.first) }.toSet()
        return Shelf.entries.filter { it in used }
    }

    private fun open(next: Shelf?) {
        shelf = next
        user.lastShelf = next?.name ?: ALL
        show()
    }

    private fun step(by: Int) {
        val order = occupied() + null
        val next = order.indexOf(shelf) + by
        if (next in order.indices) open(order[next])
    }

    private fun show() {
        // The last app of a tab may just have been moved, hidden or removed.
        if (shelf != null && shelf !in occupied()) shelf = occupied().firstOrNull()
        showAssistants()
        showTabs()
        grid.removeAllViews()
        val found =
            if (query.isNotEmpty()) {
                installed.filter { it.second.contains(query, ignoreCase = true) }
            } else {
                shown().filter { shelf == null || shelfFor(it.first) == shelf }
            }
        grid.visibility = if (found.isEmpty()) View.GONE else View.VISIBLE
        // As many as fit side by side, so that the icons sit close at any width.
        val columns = (resources.configuration.screenWidthDp / CELL_DP).coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        found.chunked(columns).forEach { apps ->
            val line = style.row()
            apps.forEach { (app, name) -> line.addView(cell(app, name), style.filling()) }
            repeat(columns - apps.size) { line.addView(style.column(), style.filling()) }
            grid.addView(line, style.below(12))
        }
    }

    private fun showTabs() {
        tabs.removeAllViews()
        (occupied() + null).forEach { each ->
            val selected = each == shelf && query.isEmpty()
            val name = getString(each?.label ?: R.string.all_apps)
            val mark = each?.icon ?: R.drawable.ic_apps
            val chip =
                style.chip(name, mark, selected) {
                    // A tab is another way to look, so what was typed goes.
                    search.text.clear()
                    open(each)
                }
            tabs.addView(chip, style.after(if (tabs.childCount == 0) 0 else 8))
            if (selected) tabScroll.post { tabScroll.smoothScrollTo(chip.left - style.dp(48), 0) }
        }
    }

    private fun cell(
        app: LauncherActivityInfo,
        name: String,
    ): TextView {
        val icon = icons.getOrPut(id(app)) { app.getBadgedIcon(0) }
        val open = { launch { launcher.startMainActivity(app.componentName, app.user, null, null) } }
        return style.appCell(name, icon) { open() }.apply {
            setOnLongClickListener {
                showActions(app, name)
                true
            }
        }
    }

    private fun showActions(
        app: LauncherActivityInfo,
        name: String,
    ) {
        val id = id(app)
        showSheet(style, name) { body, close ->
            val info =
                style.link(getString(R.string.app_info)) {
                    close()
                    launch { launcher.startAppDetailsActivity(app.componentName, app.user, null, null) }
                }
            body.addView(info, style.below(12))
            val move =
                style.link(getString(R.string.move_to_tab), getString(shelfFor(app).label)) {
                    close()
                    pickShelf(app, name)
                }
            body.addView(move, style.below(8))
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

    private fun pickShelf(
        app: LauncherActivityInfo,
        name: String,
    ) = showSheet(style, name) { body, close ->
        val current = shelfFor(app)
        val choices = style.flow()
        Shelf.entries.forEach { each ->
            val chip =
                style.chip(getString(each.label), each.icon, each == current) {
                    user.shelfOf += id(app) to each.name
                    close()
                    show()
                }
            choices.addView(chip)
        }
        body.addView(choices, style.below(12))
    }

    private companion object {
        const val CELL_DP = 80
        const val MIN_COLUMNS = 4
        const val MAX_COLUMNS = 6
        const val SWIPE_DP = 64
        const val CARD_RADIUS = 28
        const val ASSISTANTS = 5
        const val ALL = "ALL"
    }
}
