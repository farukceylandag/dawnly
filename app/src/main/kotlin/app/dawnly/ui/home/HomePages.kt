package app.dawnly.ui.home

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.UserHandle
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.core.Grid
import app.dawnly.core.Item
import app.dawnly.core.Shelf
import app.dawnly.core.Shelves
import app.dawnly.core.arrangeHome
import app.dawnly.core.compact
import app.dawnly.core.corner
import app.dawnly.core.drop
import app.dawnly.core.grabbedAt
import app.dawnly.core.place
import app.dawnly.core.resize
import app.dawnly.core.spread
import app.dawnly.core.takeFrom
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.Style
import app.dawnly.ui.label
import app.dawnly.ui.panel.PanelActivity
import app.dawnly.ui.settings.SettingsActivity
import app.dawnly.ui.showSheet

/**
 * The user's own pages, after the first one: apps and folders on a grid. Held and dragged they move
 * and group, across pages too; held and let go they offer the same things without dragging.
 */
class HomePages(
    private val activity: Activity,
    private val style: Style,
    private val pager: Pager,
    private val apps: Launchables,
    private val widgets: Widgets,
) {
    private val user = UserStore(activity)
    private var hovered: View? = null
    private var turning = 0
    private val turn =
        Runnable {
            pager.show(pager.current + turning)
            turning = 0
        }

    private var stale = true
    private var carrying = false
    private var drawn: Any? = null
    private var marked: Map<String, Int> = emptyMap()
    private var grabbed = 0 to 0
    private val launcher = activity.getSystemService(LauncherApps::class.java)
    private val changes =
        object : LauncherApps.Callback() {
            private fun changed() {
                stale = true
                pager.post(::show)
            }

            override fun onPackageAdded(
                packageName: String,
                user: UserHandle,
            ) = changed()

            override fun onPackageRemoved(
                packageName: String,
                user: UserHandle,
            ) = changed()

            override fun onPackageChanged(
                packageName: String,
                user: UserHandle,
            ) = changed()

            override fun onPackagesAvailable(
                packageNames: Array<out String>,
                user: UserHandle,
                replacing: Boolean,
            ) = changed()

            override fun onPackagesUnavailable(
                packageNames: Array<out String>,
                user: UserHandle,
                replacing: Boolean,
            ) = changed()
        }

    init {
        pager.setOnDragListener { _, event -> onDrag(event) }
        launcher.registerCallback(changes)
    }

    fun close() = launcher.unregisterCallback(changes)

    /** Draws the pages again if apps or what is stored changed; the first time it lays them out. */
    fun show() {
        // Not under a finger that is carrying something.
        if (carrying) return
        if (stale) {
            apps.load()
            stale = false
            drawn = null
        }
        val stored = user.home ?: arrange()
        val items =
            stored
                .map { item ->
                    item.copy(
                        apps =
                            item.apps
                                .map(apps::current)
                                .filter(apps::installed)
                                .distinct(),
                    )
                }.filter { it.widget?.let(widgets::exists) ?: it.apps.isNotEmpty() }
                .compact()
        if (items != user.home) user.home = items
        widgets.keepOnly(items.mapNotNull { it.widget }.toSet())
        // Only apps that are on a page matter here.
        val onPages =
            if (user.dots) {
                items
                    .flatMap { it.apps }
                    .associateWith(
                        apps::waiting,
                    ).filterValues { it > 0 }
            } else {
                emptyMap()
            }
        val wanted = items to user.appNames
        if (wanted == drawn) {
            // New dots change icons only: a rebuild would pull the cell from under a finger.
            if (onPages != marked) repaint(onPages)
            return
        }
        marked = onPages
        drawn = wanted
        pager.cut(Pager.OWN)
        repeat((items.maxOfOrNull { it.page } ?: -1) + 1) { page ->
            val grid = grid()
            grid.contentDescription = activity.getString(R.string.home_menu)
            grid.setOnLongClickListener {
                showMenu()
                true
            }
            val here = items.filter { it.page == page }
            val boxed = here.none { it.widget != null }
            here.forEach { item -> view(item, boxed)?.let(grid::addView) }
            pager.add(grid)
        }
    }

    /** Sorted into folders by kind, without the apps that already sit on the first page. */
    private fun arrange(): List<Item> {
        val shelves = Shelves()
        val ai = AiApps(activity)
        val first = ai.shown(ai.targets(false), user.chosenApps).toSet() + activity.packageName
        val hidden = user.hiddenFromDrawer
        val byShelf =
            apps.all.entries
                .filterNot { it.value.componentName.packageName in first || it.key in hidden }
                .groupBy(
                    { shelves.of(it.value.componentName.packageName, it.value.applicationInfo.category) },
                    { it.key },
                )
        return arrangeHome(Shelf.entries.map { activity.getString(it.label) to byShelf[it].orEmpty() })
    }

    private fun grid() =
        CellGrid(
            activity,
            appsHeading(),
        ).apply {
            setPadding(style.dp(20), style.dp(8), style.dp(20), style.dp(12))
            clipToPadding = false
        }

    /** The title of an apps screen and the way to find an app without looking for its group. */
    private fun appsHeading() =
        style.column().apply {
            addView(style.text(activity.getString(R.string.apps_title), Style.Text.DISPLAY, Style.Weight.STRONG))
            val search = style.panelRow()
            val words = activity.getString(R.string.search_apps)
            search.addView(style.text(words, Style.Text.BODY, tint = style.muted), style.filling())
            search.setOnClickListener {
                val find = Intent(activity, DrawerActivity::class.java)
                activity.startActivity(find.putExtra(DrawerActivity.EXTRA_SEARCH, true))
            }
            val talk =
                style.iconButton(
                    R.drawable.ic_mic,
                    activity.getString(R.string.widget_talk),
                    style.accent,
                    style.onAccent,
                )
            talk.setOnClickListener {
                val ask = Intent(activity, PanelActivity::class.java)
                activity.startActivity(ask.putExtra(PanelActivity.EXTRA_TALK, true))
            }
            search.addView(talk, LinearLayout.LayoutParams(style.dp(48), style.dp(48)))
            addView(search, style.below(8))
        }

    private fun nameOf(item: Item) =
        when {
            item.widget != null -> widgets.name(item.widget!!)
            item.apps.size == 1 && item.name.isEmpty() -> apps.name(item.apps.first())
            else -> item.name.ifEmpty { activity.getString(R.string.folder) }
        }

    /** What holding an empty part of a page offers. */
    fun showMenu() =
        activity.showSheet(style, activity.getString(R.string.home_menu)) { body, close ->
            val add =
                style.link(activity.getString(R.string.add_widget)) {
                    close()
                    widgets.pick()
                }
            body.addView(add, style.below(12))
            val news =
                style.link(activity.getString(R.string.news)) {
                    close()
                    pager.show(Pager.NEWS)
                }
            body.addView(news, style.below(8))
            val settings =
                style.link(activity.getString(R.string.settings)) {
                    close()
                    activity.startActivity(Intent(activity, SettingsActivity::class.java))
                }
            body.addView(settings, style.below(8))
        }

    /** A widget the phone has let in goes on the page in sight, or the first one after the clock. */
    fun addWidget(
        id: Int,
        width: Int,
        height: Int,
    ) {
        val page = maxOf(pager.current - Pager.OWN, 0)
        val item = Item(0, 0, 0, widget = id, width = width, height = height)
        val items = user.home.orEmpty().place(item, page)
        user.home = items
        show()
        pager.post { pager.show(items.last().page + Pager.OWN) }
    }

    /** True where a finger came down on a widget, whose own scrolling a swipe up belongs to. */
    fun onWidget(
        x: Float,
        y: Float,
    ): Boolean {
        val grid = pager.pageAt(pager.current) as? CellGrid ?: return false
        val (column, row) = grid.cellAt(x, y)
        return user.home.orEmpty().any { it.widget != null && it.covers(pager.current - Pager.OWN, column, row) }
    }

    private fun widgetView(
        item: Item,
        id: Int,
    ): View? {
        val inside = widgets.view(id) ?: return null
        return WidgetFrame(activity) { lift(it, item) }.apply {
            tag = item
            contentDescription = nameOf(item)
            addView(inside)
            addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                widgets.resize(id, right - left, bottom - top)
            }
        }
    }

    private fun view(
        item: Item,
        boxed: Boolean,
    ): View? {
        item.widget?.let { return widgetView(item, it) }
        val present = item.apps.filter(apps::has)
        if (present.isEmpty()) return null
        val single = item.apps.size == 1
        val cell =
            style.appCell(if (user.appNames) nameOf(item) else "", null) {
                if (single) apps.open(present.first()) else showFolder(item, it.takeIf { boxed })
            }
        cell.tag = item
        if (boxed) {
            cell.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            cell.setPadding(style.dp(12), style.dp(12), style.dp(12), 0)
        }
        paint(cell, item, boxed)
        cell.setOnLongClickListener {
            lift(it, item)
            true
        }
        return cell
    }

    private fun lift(
        cell: View,
        item: Item,
    ) {
        // A spare page at the end, so that there is somewhere to carry it to.
        val spare = grid()
        pager.add(spare)
        val nothing = ClipData.newPlainText("", "")
        if (!cell.startDragAndDrop(nothing, View.DragShadowBuilder(cell), item, 0)) {
            pager.cut(pager.count - 1)
            showActions(item)
        }
    }

    private fun onDrag(event: DragEvent): Boolean {
        val item = event.localState as? Item ?: return false
        val grid = pager.pageAt(pager.current) as? CellGrid
        val cell = grid?.cellAt(event.x, event.y)
        when (event.action) {
            // Where on the item the finger holds it: a wide widget moves by that cell, not its corner.
            DragEvent.ACTION_DRAG_STARTED -> {
                carrying = true
                grabbed = cell?.let { item.grabbedAt(it.first, it.second) } ?: (0 to 0)
            }

            DragEvent.ACTION_DRAG_LOCATION -> {
                hover(grid?.let { under(it, cell!!, item) })
                val edge = style.dp(EDGE_DP)
                val rtl = pager.layoutDirection == View.LAYOUT_DIRECTION_RTL
                val side =
                    when {
                        event.x < edge -> if (rtl) 1 else -1
                        event.x > pager.width - edge -> if (rtl) -1 else 1
                        else -> 0
                    }
                turnTowards(side)
            }

            DragEvent.ACTION_DROP -> {
                val page = pager.current - Pager.OWN
                val to = if (cell == CellGrid.NOWHERE && page != item.page) grid.free() else cell
                if (to != null && to != CellGrid.NOWHERE) dropped(item, page, to.first, to.second)
            }

            DragEvent.ACTION_DRAG_ENDED -> {
                carrying = false
                turnTowards(0)
                hover(null)
                // The pages are rebuilt after the drag has been dealt with, not under it.
                drawn = null
                pager.post(::show)
            }
        }
        return true
    }

    private fun under(
        grid: CellGrid,
        cell: Pair<Int, Int>,
        dragged: Item,
    ): View? =
        (0 until grid.childCount)
            .map(grid::getChildAt)
            .find {
                val item = it.tag as? Item ?: return@find false
                item != dragged && item.covers(item.page, cell.first, cell.second)
            }

    private fun turnTowards(side: Int) {
        if (side == turning) return
        pager.removeCallbacks(turn)
        turning = side
        // The page after the news is the clock page: nothing is carried onto it.
        if (side != 0 && pager.current + side >= Pager.OWN) pager.postDelayed(turn, TURN_MILLIS)
    }

    private fun dropped(
        item: Item,
        page: Int,
        x: Int,
        y: Int,
    ) {
        val (column, row) = item.corner(x, y, grabbed)
        if (page == item.page && column == item.x && row == item.y) {
            pager.post { showActions(item) }
        } else {
            user.home = user.home.orEmpty().drop(item, page, column, row)
        }
    }

    private fun hover(cell: View?) {
        if (cell === hovered) return
        listOf(hovered to 1f, cell to HOVER_SCALE).forEach { (view, scale) ->
            view
                ?.animate()
                ?.scaleX(scale)
                ?.scaleY(scale)
                ?.start()
        }
        hovered = cell
    }

    /** A widget's width and height in cells, one tap each. */
    private fun sizes(
        item: Item,
        body: ViewGroup,
        close: () -> Unit,
    ) {
        fun choose(
            words: Int,
            most: Int,
            now: Int,
            pick: (Int) -> Unit,
        ) {
            body.addView(style.text(activity.getString(words), Style.Text.CAPTION, tint = style.muted), style.below(8))
            val flow = style.flow()
            (1..most).forEach { size ->
                val chip =
                    style.chip("$size", 0, size == now) {
                        close()
                        pick(size)
                    }
                chip.contentDescription = "${activity.getString(words)} $size"
                flow.addView(chip)
            }
            body.addView(flow, style.below(4))
        }
        choose(R.string.width, Grid.columns, item.width) { width -> change { it.resize(item, width, item.height) } }
        choose(R.string.height, Grid.ROWS, item.height) { height -> change { it.resize(item, item.width, height) } }
    }

    private fun change(edit: (List<Item>) -> List<Item>) {
        user.home = edit(user.home.orEmpty())
        show()
    }

    private fun paint(
        cell: TextView,
        item: Item,
        boxed: Boolean,
    ) {
        val present = item.apps.filter(apps::has)
        val count = if (user.dots) apps.waiting(present) else 0
        cell.contentDescription = apps.spoken(nameOf(item), count > 0)
        if (boxed) {
            cell.background = style.group(present.mapNotNull(apps::freshIcon), count)
            return
        }
        val face =
            if (item.apps.size == 1) {
                apps.freshIcon(present.first())
            } else {
                style.folderPicture(present.take(FACES).mapNotNull(apps::freshIcon))
            }
        style.picture(cell, if (count > 0) face?.let { style.dotted(it, count) } else face)
    }

    private fun repaint(now: Map<String, Int>) {
        marked = now
        for (page in Pager.OWN until pager.count) {
            val grid = pager.pageAt(page) as? ViewGroup ?: continue
            for (at in 0 until grid.childCount) {
                val cell = grid.getChildAt(at) as? TextView ?: continue
                val boxed = (0 until grid.childCount).none { (grid.getChildAt(it).tag as? Item)?.widget != null }
                (cell.tag as? Item)?.let { paint(cell, it, boxed) }
            }
        }
    }

    private fun showFolder(
        folder: Item,
        from: View?,
    ) = activity.showSheet(style, nameOf(folder), from = from) { body, close ->
        val cells =
            folder.apps.filter(apps::has).map { id ->
                style
                    .appCell(apps.name(id), apps.face(id, style, user.dots)) {
                        close()
                        apps.open(id)
                    }.apply {
                        contentDescription = apps.spoken(apps.name(id), user.dots && apps.waiting(id) > 0)
                        setOnLongClickListener {
                            close()
                            showMember(folder, id)
                            true
                        }
                    }
            }
        val box = style.column()
        cells.chunked(Grid.columns).forEach { line ->
            val row = style.row()
            line.forEach { row.addView(it, style.filling()) }
            // A plain View takes all the height it is offered, which a group opened full screen has.
            repeat(Grid.columns - line.size) { row.addView(Space(activity), style.filling()) }
            box.addView(row, style.below(12))
        }
        body.addView(box, style.below(4))
    }

    private fun showMember(
        folder: Item,
        id: String,
    ) = activity.showSheet(style, apps.name(id)) { body, close ->
        fun row(
            words: Int,
            action: () -> Unit,
        ) = body.addView(
            style.link(activity.getString(words)) {
                close()
                action()
            },
            style.below(8),
        )
        row(R.string.app_info) { apps.details(id) }
        row(R.string.take_out) {
            change { it.takeFrom(folder, id).place(Item(0, 0, 0, listOf(id)), folder.page) }
        }
        row(R.string.remove_from_home) { change { it.takeFrom(folder, id) } }
    }

    /** Everything dragging does, for those who do not drag. */
    private fun showActions(item: Item) =
        activity.showSheet(style, nameOf(item)) { body, close ->
            fun row(
                words: Int,
                action: () -> Unit,
            ) = body.addView(
                style.link(activity.getString(words)) {
                    close()
                    action()
                },
                style.below(8),
            )
            if (item.apps.size > 1) {
                val name = style.field(activity.getString(R.string.folder), maxLines = 1)
                name.setText(item.name)
                body.addView(name, style.below(12))
                val save = activity.getString(R.string.save)
                body.addView(
                    style.button(save, drawable = R.drawable.ic_check) {
                        close()
                        change { items ->
                            items.map {
                                if (it ==
                                    item
                                ) {
                                    it.copy(name = name.text.toString().trim())
                                } else {
                                    it
                                }
                            }
                        }
                    },
                    style.below(8),
                )
                row(R.string.ungroup) { change { it.spread(item) } }
            } else if (item.widget == null) {
                apps.addShortcuts(item.apps.first(), style, body, close)
                if (item.apps.first() in apps.all) row(R.string.app_info) { apps.details(item.apps.first()) }
            }
            if (item.widget == null) row(R.string.group_with) { pickPartner(item) }
            item.widget?.let { id ->
                if (widgets.canEdit(id)) row(R.string.edit) { widgets.edit(id) }
                sizes(item, body, close)
            }
            if (item.page > 0) row(R.string.page_before) { change { it.minus(item).place(item, item.page - 1) } }
            row(R.string.page_after) { change { it.minus(item).place(item, item.page + 1) } }
            row(R.string.remove_from_home) {
                item.widget?.let(widgets::delete)
                change { it - item }
            }
        }

    /** Grouping for those who do not drag. */
    private fun pickPartner(item: Item) =
        activity.showSheet(style, activity.getString(R.string.group_with)) { body, close ->
            user.home
                .orEmpty()
                .filter { it.page == item.page && it.widget == null && it != item }
                .forEach { other ->
                    val row =
                        style.link(nameOf(other)) {
                            close()
                            change { it.drop(item, other.page, other.x, other.y) }
                        }
                    body.addView(row, style.below(8))
                }
        }

    private companion object {
        const val FACES = 4
        const val EDGE_DP = 32
        const val TURN_MILLIS = 500L
        const val HOVER_SCALE = 1.15f
    }
}
