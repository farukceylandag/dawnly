package app.dawnly.ui.home

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherActivityInfo
import android.graphics.Rect
import android.icu.text.AlphabeticIndex
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.DragEvent
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.core.Folder
import app.dawnly.core.Item
import app.dawnly.core.Shelf
import app.dawnly.core.Shelves
import app.dawnly.core.arrange
import app.dawnly.core.holding
import app.dawnly.core.join
import app.dawnly.core.leave
import app.dawnly.core.place
import app.dawnly.core.rename
import app.dawnly.core.ungroup
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.Style
import app.dawnly.ui.icon
import app.dawnly.ui.label
import app.dawnly.ui.open
import app.dawnly.ui.panel.PanelActivity
import app.dawnly.ui.showScreen
import app.dawnly.ui.showSheet
import app.dawnly.ui.showWallpaperIfChosen
import app.dawnly.ui.unlockThen
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * Every app, on tabs by kind, with search across all of them. Swiping sideways changes the tab.
 * A held app can be moved to another tab or hidden; typing its name still finds it.
 * On a tab, an app dragged onto another makes a folder.
 */
class DrawerActivity : Activity() {
    private val style by lazy { Style(this) }
    private val user by lazy { UserStore(this) }
    private val shelves = Shelves()
    private val launchables by lazy { Launchables(this) }
    private val apps by lazy { AiApps(this) }
    private lateinit var assistants: LinearLayout
    private lateinit var grid: LinearLayout
    private lateinit var tabs: LinearLayout
    private lateinit var tabScroll: HorizontalScrollView
    private lateinit var installed: List<Pair<LauncherActivityInfo, String>>
    private var query = ""
    private var hovered: View? = null
    private lateinit var search: EditText
    private lateinit var letters: LetterStrip
    private lateinit var others: LinearLayout
    private var columns = MIN_COLUMNS
    private var firstOf = emptyList<Int>()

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
                    val strip = IntArray(2).also(letters::getLocationOnScreen)[1]
                    if (abs(up.x - down.x) < style.dp(SWIPE_DP) || down.rawY >= strip ||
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
        showWallpaperIfChosen()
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
        letters = LetterStrip(this, style, ::goTo)
        val foot = style.column()
        foot.addView(letters)
        foot.addView(searchBar())
        val screen = showScreen(style, top, foot)
        assistants = style.row()
        assistants.background = style.glass(CARD_RADIUS)
        assistants.setPadding(style.dp(8), style.dp(12), style.dp(8), style.dp(10))
        screen.addView(assistants)
        grid = style.column()
        grid.background = style.glass(CARD_RADIUS)
        grid.setPadding(style.dp(8), style.dp(2), style.dp(8), style.dp(12))
        grid.setOnDragListener(::onDrag)
        screen.addView(grid, style.below(10))
        others = style.column()
        screen.addView(others)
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
        if (intent.getBooleanExtra(EXTRA_SEARCH, false)) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
            search.requestFocus()
        }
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
            val cell =
                style.appCell(apps.name(packageName), apps.icon(packageName)) {
                    launchables.guarded(packageName) { open(start) }
                }
            assistants.addView(cell, style.filling())
        }
        assistants.visibility = if (query.isEmpty() && assistants.childCount > 0) View.VISIBLE else View.GONE
    }

    /** Apps come and go while we are away. */
    private val dots = mutableListOf<() -> Unit>()

    /** A work or private profile was switched on or off. */
    private val profiles =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) = load()
        }

    override fun onResume() {
        super.onResume()
        val changes =
            IntentFilter().apply {
                addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
                addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    addAction(Intent.ACTION_PROFILE_AVAILABLE)
                    addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
                }
            }
        registerReceiver(profiles, changes)
        load()
        // Dots follow what arrives while the list is open.
        var seen = DawnlyListener.waiting
        DawnlyListener.onChange = {
            if (user.dots && DawnlyListener.waiting != seen) {
                seen = DawnlyListener.waiting
                // Icons only: a rebuild would pull the cell from under a finger.
                dots.forEach { it() }
            }
        }
    }

    override fun onPause() {
        DawnlyListener.onChange = null
        unregisterReceiver(profiles)
        super.onPause()
    }

    private fun load() {
        launchables.load()
        installed = launchables.all.values.map { it to it.label.toString() }
        shelf = Shelf.entries.find { it.name == user.lastShelf } ?: occupied().firstOrNull()
        if (user.lastShelf == ALL) shelf = null
        show()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // What was a swipe must not also open the app it started on.
        if (swipes.onTouchEvent(event)) event.action = MotionEvent.ACTION_CANCEL
        return super.dispatchTouchEvent(event)
    }

    private fun id(app: LauncherActivityInfo) = launchables.idOf(app)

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
        dots.clear()
        val found =
            if (query.isNotEmpty()) {
                val kept = if (user.lockHidden) shown() else installed
                kept.filter { it.second.contains(query, ignoreCase = true) }
            } else {
                shown().filter { shelf == null || shelfFor(it.first) == shelf }
            }
        grid.visibility = if (found.isEmpty()) View.GONE else View.VISIBLE
        val cells = cells(found)
        // As many as fit side by side, so that the icons sit close at any width.
        columns = (resources.configuration.screenWidthDp / CELL_DP).coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        lines(grid, cells, columns)
        showLetters(if (shelf == null && query.isEmpty()) found.map { it.second } else emptyList())
        showOthers()
    }

    private fun showLetters(names: List<String>) {
        // The alphabet's own sections: Chinese and Japanese names fall under a few headings, not one each.
        val index =
            AlphabeticIndex<Unit>(resources.configuration.locales[0])
                .addLabels(Locale.ENGLISH)
                // Names that start with a digit or a sign.
                .setUnderflowLabel("#")
                .buildImmutableIndex()
        val firsts = names.map { index.getBucket(index.getBucketIndex(it.trim())).label }
        val distinct = firsts.distinct()
        firstOf = distinct.map(firsts::indexOf)
        letters.show(distinct)
    }

    private fun goTo(letter: Int) {
        val line = grid.getChildAt((firstOf.getOrNull(letter) ?: return) / columns) ?: return
        (grid.parent.parent as ScrollView).smoothScrollTo(0, grid.top + line.top)
    }

    /** Under the apps: people while searching, hidden apps and the other profiles otherwise. */
    private fun showOthers() {
        others.removeAllViews()
        if (query.length >= 2) return showPeople()
        if (query.isNotEmpty()) return
        if (user.lockHidden && installed.any { id(it.first) in user.hiddenFromDrawer }) {
            val hidden = style.link(getString(R.string.hidden_apps)) { unlockThen(::showHidden) }
            others.addView(hidden, style.below(10))
        }
        launchables.otherProfiles().forEach { (profile, quiet) ->
            val name = if (launchables.isPrivate(profile)) R.string.private_space else R.string.work_apps
            val state = getString(if (quiet) R.string.off else R.string.on)
            val row = style.link(getString(name), state) { launchables.setQuiet(profile, !quiet) }
            others.addView(row, style.below(10))
        }
    }

    private fun showPeople() {
        if (!ContactSearch.allowed(this)) {
            val ask =
                style.link(getString(R.string.search_contacts)) {
                    requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), CONTACTS_REQUEST)
                }
            others.addView(ask, style.below(10))
            return
        }
        val typed = query
        thread {
            val people = ContactSearch.matching(applicationContext, typed, PEOPLE)
            runOnUiThread {
                // Only for what is still typed, and only once.
                if (typed != query || isDestroyed) return@runOnUiThread
                others.removeAllViews()
                people.forEach { person ->
                    val face = style.person(person.name, person.photo)
                    val row = style.link(person.name, picture = face) { open(Intent(Intent.ACTION_VIEW, person.link)) }
                    others.addView(row, style.below(8))
                }
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        if (requestCode != CONTACTS_REQUEST) return
        val refusedForGood =
            !ContactSearch.allowed(this) && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)
        if (refusedForGood && grantResults.isNotEmpty()) {
            val here = Uri.fromParts("package", packageName, null)
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, here))
        }
        show()
    }

    private fun showHidden() =
        showSheet(style, getString(R.string.hidden_apps)) { body, close ->
            installed.filter { id(it.first) in user.hiddenFromDrawer }.forEach { (app, name) ->
                val row =
                    style.link(name, picture = launchables.freshIcon(id(app))) {
                        close()
                        // The lock was just opened for this list.
                        launchables.openUnlocked(id(app))
                    }
                row.setOnLongClickListener {
                    close()
                    showActions(app, name)
                    true
                }
                body.addView(row, style.below(8))
            }
        }

    /** A tab shows its folders first. All apps and search stay flat, so everything is found there. */
    private fun cells(found: List<Pair<LauncherActivityInfo, String>>): List<View> {
        val tab = shelf?.takeIf { query.isEmpty() } ?: return found.map { cell(it.first, it.second) }
        val byId = found.associateBy { id(it.first) }
        val (folders, loose) = user.folders.arrange(tab, found.map { id(it.first) })
        return folders.map { folder -> folderCell(folder, folder.apps.mapNotNull(byId::get)) } +
            loose.mapNotNull(byId::get).map { cell(it.first, it.second) }
    }

    private fun lines(
        into: LinearLayout,
        cells: List<View>,
        columns: Int,
    ) = cells.chunked(columns).forEach { row ->
        val line = style.row()
        row.forEach { line.addView(it, style.filling()) }
        repeat(columns - row.size) { line.addView(style.column(), style.filling()) }
        into.addView(line, style.below(12))
    }

    /** Draws the cell now and again whenever the waiting apps change. */
    private fun wearDots(
        cell: TextView,
        paint: () -> Unit,
    ) {
        paint()
        dots += paint
    }

    private fun nameOf(folder: Folder) = folder.name.ifEmpty { getString(R.string.folder) }

    private fun folderCell(
        folder: Folder,
        members: List<Pair<LauncherActivityInfo, String>>,
    ): TextView =
        style.appCell(nameOf(folder), null) { showFolder(folder, members) }.apply {
            wearDots(this) {
                val face = style.folderPicture(members.take(FACES).mapNotNull { launchables.freshIcon(id(it.first)) })
                val count = if (user.dots) launchables.waiting(members.map { id(it.first) }) else 0
                style.picture(this, if (count > 0) style.dotted(face, count) else face)
                contentDescription = launchables.spoken(nameOf(folder), count > 0)
            }
            tag = folder.apps.first()
            setOnLongClickListener {
                showFolderActions(folder)
                true
            }
        }

    private fun showFolder(
        folder: Folder,
        members: List<Pair<LauncherActivityInfo, String>>,
    ) = showSheet(style, nameOf(folder)) { body, close ->
        val cells =
            members.map { (app, name) ->
                cell(app, name).apply {
                    setOnClickListener {
                        close()
                        launchables.open(id(app))
                    }
                    setOnLongClickListener {
                        close()
                        showActions(app, name)
                        true
                    }
                }
            }
        val box = style.column()
        lines(box, cells, MIN_COLUMNS)
        body.addView(box, style.below(4))
    }

    private fun showFolderActions(folder: Folder) =
        showSheet(style, nameOf(folder)) { body, close ->
            val member = folder.apps.first()
            val name = style.field(getString(R.string.folder), maxLines = 1)
            name.setText(folder.name)
            body.addView(name, style.below(12))
            val save =
                style.button(getString(R.string.save), drawable = R.drawable.ic_check) {
                    user.folders = user.folders.rename(member, name.text.toString().trim())
                    close()
                    show()
                }
            body.addView(save, style.below(8))
            val apart =
                style.link(getString(R.string.ungroup)) {
                    user.folders = user.folders.ungroup(member)
                    close()
                    show()
                }
            body.addView(apart, style.below(8))
        }

    /** Held and let go: the app's choices. Held and dragged onto another: the two are grouped. */
    private fun onDrag(
        view: View,
        event: DragEvent,
    ): Boolean {
        val app = event.localState as? String ?: return false
        val line = (0 until grid.childCount).map(grid::getChildAt).find { event.y < it.bottom } as? ViewGroup
        val target =
            line?.let { row ->
                (0 until row.childCount)
                    .map(row::getChildAt)
                    .find { event.x >= it.left && event.x < it.right && it.tag != null }
            }
        when (event.action) {
            DragEvent.ACTION_DRAG_LOCATION -> {
                hover(target?.takeIf { it.tag != app })
                // The row above and below are asked into view too, so that a long tab scrolls along.
                line?.requestRectangleOnScreen(Rect(0, -line.height, line.width, 2 * line.height))
            }

            DragEvent.ACTION_DROP -> {
                drop(app, target?.tag as? String)
            }

            DragEvent.ACTION_DRAG_ENDED, DragEvent.ACTION_DRAG_EXITED -> {
                hover(null)
            }
        }
        return true
    }

    private fun drop(
        app: String,
        target: String?,
    ) {
        val tab = shelf ?: return
        // The grid is rebuilt after the drag has been dealt with, not under it.
        grid.post {
            if (target == app) {
                installed.find { id(it.first) == app }?.let { showActions(it.first, it.second) }
            } else if (target != null) {
                user.folders = user.folders.join(app, target, tab)
                show()
            }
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
    ): TextView =
        style.appCell(name, null) { launchables.open(id(app)) }.apply {
            tag = id(app)
            wearDots(this) {
                style.picture(this, launchables.face(id(app), style, user.dots))
                contentDescription = launchables.spoken(name, user.dots && launchables.waiting(id(app)) > 0)
            }
            setOnLongClickListener {
                val grouping = shelf != null && query.isEmpty()
                val nothing = ClipData.newPlainText("", "")
                if (!grouping || !startDragAndDrop(nothing, View.DragShadowBuilder(this), id(app), 0)) {
                    showActions(app, name)
                }
                true
            }
        }

    private fun showActions(
        app: LauncherActivityInfo,
        name: String,
    ) {
        val id = id(app)
        showSheet(style, name) { body, close ->
            launchables.addShortcuts(id, style, body, close)
            val info =
                style.link(getString(R.string.app_info)) {
                    close()
                    launchables.details(id)
                }
            body.addView(info, style.below(12))
            val add =
                style.link(getString(R.string.add_to_home)) {
                    close()
                    user.home = user.home.orEmpty().place(Item(0, 0, 0, listOf(id)))
                    Toast.makeText(this, R.string.added_to_home, Toast.LENGTH_SHORT).show()
                }
            body.addView(add, style.below(8))
            val move =
                style.link(getString(R.string.move_to_tab), getString(shelfFor(app).label)) {
                    close()
                    pickShelf(app, name)
                }
            body.addView(move, style.below(8))
            if (user.folders.holding(id) != null) {
                val out =
                    style.link(getString(R.string.take_out)) {
                        user.folders = user.folders.leave(id)
                        close()
                        show()
                    }
                body.addView(out, style.below(8))
            }
            val tab = shelf
            if (tab != null && query.isEmpty()) {
                val group =
                    style.link(getString(R.string.group_with)) {
                        close()
                        pickPartner(id, tab)
                    }
                body.addView(group, style.below(8))
            }
            val hidden = id in user.hiddenFromDrawer
            val toggle =
                style.link(getString(if (hidden) R.string.show_app else R.string.hide_app)) {
                    close()
                    val flip = {
                        user.hiddenFromDrawer = if (hidden) user.hiddenFromDrawer - id else user.hiddenFromDrawer + id
                        show()
                    }
                    // Bringing a locked app back is as good as opening it.
                    if (hidden && user.lockHidden) unlockThen(flip) else flip()
                }
            body.addView(toggle, style.below(8))
        }
    }

    /** A folder for those who do not drag. */
    private fun pickPartner(
        dragged: String,
        tab: Shelf,
    ) = showSheet(style, getString(R.string.group_with)) { body, close ->
        shown()
            .filter { shelfFor(it.first) == tab && id(it.first) != dragged }
            .forEach { (other, name) ->
                val row =
                    style.link(name, picture = launchables.freshIcon(id(other))) {
                        user.folders = user.folders.join(dragged, id(other), tab)
                        close()
                        show()
                    }
                body.addView(row, style.below(8))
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
                    if (each != current) user.folders = user.folders.leave(id(app))
                    close()
                    show()
                }
            choices.addView(chip)
        }
        body.addView(choices, style.below(12))
    }

    companion object {
        /** Opens with the keyboard up, ready to type the name of an app. */
        const val EXTRA_SEARCH = "search"

        const val CELL_DP = 80
        const val PEOPLE = 5
        const val CONTACTS_REQUEST = 3
        const val MIN_COLUMNS = 4
        const val MAX_COLUMNS = 6
        const val SWIPE_DP = 64
        const val CARD_RADIUS = 28
        const val ASSISTANTS = 5
        const val FACES = 4
        const val HOVER_SCALE = 1.15f
        const val ALL = "ALL"
    }
}
