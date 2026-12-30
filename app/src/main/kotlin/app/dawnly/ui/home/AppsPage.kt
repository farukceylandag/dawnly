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
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.DragEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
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
import app.dawnly.ui.redraw
import app.dawnly.ui.showSheet
import app.dawnly.ui.unlockThen
import java.util.Locale
import kotlin.concurrent.thread

/**
 * The page right of home: every app, on tabs by kind, with search across all of them.
 * A held app can be moved to another tab or hidden; typing its name still finds it.
 * On a tab, an app dragged onto another makes a folder.
 */
class AppsPage(
    private val activity: Activity,
    private val style: Style,
    private val launchables: Launchables,
    private val onPlaced: () -> Unit,
) {
    private val user = UserStore(activity)
    private val shelves = Shelves()
    private val apps = AiApps(activity)
    private lateinit var scroll: ScrollView
    private var watching = false
    private var shownFor = ""
    private var unread = true
    private var seenProfiles = ""
    private var hidden: (() -> Unit)? = null

    fun appsChanged() {
        unread = true
        if (watching) load()
    }

    fun closeHidden() {
        hidden?.invoke()
        hidden = null
    }

    private var marked = emptyMap<String, Int>()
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

    /** The page itself. It is empty until [start] has read the apps. */
    val view: View = build().also(::clearKeyboard)

    /** The page reaches down to the dock, so the keyboard covers its lower part unless it makes room. */
    private fun clearKeyboard(page: View) =
        page.setOnApplyWindowInsetsListener { view, insets ->
            val keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
            val at = IntArray(2).also(view::getLocationInWindow)
            val below = view.rootView.height - at[1] - view.height
            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, maxOf(0, keyboard - below))
            insets
        }

    private fun build(): View {
        tabs = style.row()
        tabs.setPadding(style.dp(4), style.dp(8), style.dp(4), style.dp(4))
        tabScroll = HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled = false }
        tabScroll.addView(tabs)

        search = style.field(activity.getString(R.string.search_apps), maxLines = 1)
        val page = style.column()
        page.setPadding(style.dp(16), style.dp(12), style.dp(16), 0)
        val title = style.text(activity.getString(R.string.apps_title), Style.Text.DISPLAY, Style.Weight.STRONG)
        title.setPadding(style.dp(6), style.dp(6), style.dp(6), style.dp(8))
        page.addView(title)
        page.addView(searchBar())
        page.addView(tabScroll, style.below(4))
        letters = LetterStrip(activity, style, ::goTo)
        val list = style.column()
        scroll =
            ScrollView(activity).apply {
                isVerticalScrollBarEnabled = false
                isVerticalFadingEdgeEnabled = true
                setFadingEdgeLength(style.dp(24))
                addView(list)
                // Glass shows what is behind it, so it is drawn again as it moves.
                setOnScrollChangeListener { _, _, _, _, _ -> list.redraw() }
            }
        page.addView(scroll, LinearLayout.LayoutParams(Style.MATCH, 0, 1f))
        page.addView(letters)
        assistants = style.row()
        assistants.background = style.glass(CARD_RADIUS)
        assistants.setPadding(style.dp(8), style.dp(12), style.dp(8), style.dp(10))
        list.addView(assistants, style.below(6))
        grid = style.column()
        grid.background = style.glass(CARD_RADIUS)
        grid.setPadding(style.dp(8), style.dp(2), style.dp(8), style.dp(12))
        grid.setOnDragListener(::onDrag)
        list.addView(grid, style.below(10))
        others = style.column()
        list.addView(others)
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
        return page
    }

    /** What is dragged sideways itself, so that the home pages stay put under it. */
    fun holds(event: MotionEvent) =
        listOf(tabScroll, letters).any {
            it.isShown &&
                Rect().let { at -> it.getGlobalVisibleRect(at) && at.contains(event.rawX.toInt(), event.rawY.toInt()) }
        }

    /** Ready to type the name of an app. */
    fun type() {
        // Once the page has come to rest: the keyboard is refused to a field still off the screen.
        search.postDelayed({
            search.requestFocus()
            activity.getSystemService(InputMethodManager::class.java).showSoftInput(search, 0)
        }, TURN_MILLIS)
    }

    /** Puts away what was typed and the keyboard. False if there was nothing to put away. */
    fun clear(): Boolean {
        val typed = query.isNotEmpty()
        if (typed) search.text.clear()
        search.clearFocus()
        activity.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(search.windowToken, 0)
        return typed
    }

    /** Type to find an app, or tap the mic to ask something instead. */
    private fun searchBar() =
        style.panelRow().apply {
            search.background = null
            addView(search, style.filling())
            val talk =
                style.iconButton(
                    R.drawable.ic_mic,
                    activity.getString(R.string.widget_talk),
                    style.accent,
                    style.onAccent,
                )
            talk.setOnClickListener {
                activity.startActivity(
                    Intent(activity, PanelActivity::class.java).putExtra(PanelActivity.EXTRA_TALK, true),
                )
            }
            addView(talk, LinearLayout.LayoutParams(style.dp(48), style.dp(48)))
        }

    /** The AI apps stay on top of every tab. */
    private fun showAssistants() {
        assistants.removeAllViews()
        apps.shown(apps.targets(false), user.chosenApps).take(ASSISTANTS).forEach { packageName ->
            val start = activity.packageManager.getLaunchIntentForPackage(packageName) ?: return@forEach
            val cell =
                style.appCell(apps.name(packageName), apps.icon(packageName)) {
                    launchables.guarded(packageName) { activity.open(start) }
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
            ) = load(anyway = true)
        }

    fun start() {
        if (!watching) {
            val changes =
                IntentFilter().apply {
                    addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
                    addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                        addAction(Intent.ACTION_PROFILE_AVAILABLE)
                        addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
                    }
                }
            activity.registerReceiver(profiles, changes)
            watching = true
        }
        load()
    }

    fun stop() {
        if (watching) activity.unregisterReceiver(profiles)
        watching = false
    }

    /** Dots follow what arrives. Icons only: a rebuild would pull the cell from under a finger. */
    fun showDots() {
        if (user.dots && DawnlyListener.waiting != marked) {
            marked = DawnlyListener.waiting
            dots.forEach { it() }
        }
    }

    /** The list is made again only when the apps or the way they are sorted have changed. */
    private fun load(anyway: Boolean = false) {
        // Reading every app takes long enough to be felt on the way home, so only when something changed.
        // A private space may have locked or opened while nobody was listening.
        val quiet = launchables.otherProfiles().toString()
        if (unread || anyway || quiet != seenProfiles) launchables.load()
        unread = false
        seenProfiles = quiet
        val now =
            listOf(
                launchables.all.keys,
                launchables.otherProfiles(),
                user.hiddenFromDrawer,
                user.shelfOf,
                user.folders,
                user.chosenApps,
                user.lockHidden,
                user.dots,
            ).toString()
        if (!anyway && now == shownFor) return showDots()
        shownFor = now
        installed = launchables.all.values.map { it to it.label.toString() }
        shelf = Shelf.entries.find { it.name == user.lastShelf } ?: occupied().firstOrNull()
        if (user.lastShelf == ALL) shelf = null
        show()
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

    private fun show() {
        if (!::installed.isInitialized) return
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
        columns = (activity.resources.configuration.screenWidthDp / CELL_DP).coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        lines(grid, cells, columns)
        showLetters(if (shelf == null && query.isEmpty()) found.map { it.second } else emptyList())
        showOthers()
    }

    private fun showLetters(names: List<String>) {
        // The alphabet's own sections: Chinese and Japanese names fall under a few headings, not one each.
        val index =
            AlphabeticIndex<Unit>(activity.resources.configuration.locales[0])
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
        scroll.smoothScrollTo(0, grid.top + line.top)
    }

    /** Under the apps: people while searching, hidden apps and the other profiles otherwise. */
    private fun showOthers() {
        others.removeAllViews()
        if (query.length >= 2) return showPeople()
        if (query.isNotEmpty()) return
        if (user.lockHidden && installed.any { id(it.first) in user.hiddenFromDrawer }) {
            val hidden = style.link(activity.getString(R.string.hidden_apps)) { activity.unlockThen(::showHidden) }
            others.addView(hidden, style.below(10))
        }
        launchables.otherProfiles().forEach { (profile, quiet) ->
            val name = if (launchables.isPrivate(profile)) R.string.private_space else R.string.work_apps
            val state = activity.getString(if (quiet) R.string.off else R.string.on)
            val row = style.link(activity.getString(name), state) { launchables.setQuiet(profile, !quiet) }
            others.addView(row, style.below(10))
        }
    }

    private fun showPeople() {
        if (!ContactSearch.allowed(activity)) {
            val ask =
                style.link(activity.getString(R.string.search_contacts)) {
                    activity.requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), CONTACTS_REQUEST)
                }
            others.addView(ask, style.below(10))
            return
        }
        val typed = query
        thread {
            val people = ContactSearch.matching(activity.applicationContext, typed, PEOPLE)
            activity.runOnUiThread {
                // Only for what is still typed, and only once.
                if (typed != query || activity.isDestroyed) return@runOnUiThread
                others.removeAllViews()
                people.forEach { person ->
                    val face = style.person(person.name, person.photo)
                    val row =
                        style.link(
                            person.name,
                            picture = face,
                        ) { activity.open(Intent(Intent.ACTION_VIEW, person.link)) }
                    others.addView(row, style.below(8))
                }
            }
        }
    }

    /** The answer to the question about contacts. */
    fun onContactsAnswer(grantResults: IntArray) {
        val refusedForGood =
            !ContactSearch.allowed(activity) &&
                !activity.shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)
        if (refusedForGood && grantResults.isNotEmpty()) {
            val here = Uri.fromParts("package", activity.packageName, null)
            activity.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, here))
        }
        show()
    }

    private fun showHidden() =
        activity.showSheet(style, activity.getString(R.string.hidden_apps)) { body, close ->
            hidden = close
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

    private fun nameOf(folder: Folder) = folder.name.ifEmpty { activity.getString(R.string.folder) }

    private fun folderCell(
        folder: Folder,
        members: List<Pair<LauncherActivityInfo, String>>,
    ): TextView =
        style.appCell(nameOf(folder), null) {}.apply {
            setOnClickListener { showFolder(folder, members, this) }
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
        from: View,
    ) = activity.showSheet(style, nameOf(folder), from = from) { body, close ->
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
        activity.showSheet(style, nameOf(folder)) { body, close ->
            val member = folder.apps.first()
            val name = style.field(activity.getString(R.string.folder), maxLines = 1)
            name.setText(folder.name)
            body.addView(name, style.below(12))
            val save =
                style.button(activity.getString(R.string.save), drawable = R.drawable.ic_check) {
                    user.folders = user.folders.rename(member, name.text.toString().trim())
                    close()
                    show()
                }
            body.addView(save, style.below(8))
            val apart =
                style.link(activity.getString(R.string.ungroup)) {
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
            val name = activity.getString(each?.label ?: R.string.all_apps)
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
        activity.showSheet(style, name) { body, close ->
            if (id in user.hiddenFromDrawer) this@AppsPage.hidden = close
            launchables.addShortcuts(id, style, body, close)
            val info =
                style.link(activity.getString(R.string.app_info)) {
                    close()
                    launchables.details(id)
                }
            body.addView(info, style.below(12))
            val add =
                style.link(activity.getString(R.string.add_to_home)) {
                    close()
                    user.home = user.home.orEmpty().place(Item(0, 0, 0, listOf(id)))
                    onPlaced()
                    Toast.makeText(activity, R.string.added_to_home, Toast.LENGTH_SHORT).show()
                }
            body.addView(add, style.below(8))
            val move =
                style.link(activity.getString(R.string.move_to_tab), activity.getString(shelfFor(app).label)) {
                    close()
                    pickShelf(app, name)
                }
            body.addView(move, style.below(8))
            if (user.folders.holding(id) != null) {
                val out =
                    style.link(activity.getString(R.string.take_out)) {
                        user.folders = user.folders.leave(id)
                        close()
                        show()
                    }
                body.addView(out, style.below(8))
            }
            val tab = shelf
            if (tab != null && query.isEmpty()) {
                val group =
                    style.link(activity.getString(R.string.group_with)) {
                        close()
                        pickPartner(id, tab)
                    }
                body.addView(group, style.below(8))
            }
            val hidden = id in user.hiddenFromDrawer
            val toggle =
                style.link(activity.getString(if (hidden) R.string.show_app else R.string.hide_app)) {
                    close()
                    val flip = {
                        user.hiddenFromDrawer = if (hidden) user.hiddenFromDrawer - id else user.hiddenFromDrawer + id
                        show()
                    }
                    // Bringing a locked app back is as good as opening it.
                    if (hidden && user.lockHidden) activity.unlockThen(flip) else flip()
                }
            body.addView(toggle, style.below(8))
        }
    }

    /** A folder for those who do not drag. */
    private fun pickPartner(
        dragged: String,
        tab: Shelf,
    ) = activity.showSheet(style, activity.getString(R.string.group_with)) { body, close ->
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
    ) = activity.showSheet(style, name) { body, close ->
        val current = shelfFor(app)
        val choices = style.flow()
        Shelf.entries.forEach { each ->
            val chip =
                style.chip(activity.getString(each.label), each.icon, each == current) {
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
        const val CONTACTS_REQUEST = 3

        private const val CELL_DP = 80
        private const val TURN_MILLIS = 400L
        private const val PEOPLE = 5
        private const val MIN_COLUMNS = 4
        private const val MAX_COLUMNS = 6
        private const val CARD_RADIUS = 28
        private const val ASSISTANTS = 5
        private const val FACES = 4
        private const val HOVER_SCALE = 1.15f
        private const val ALL = "ALL"
    }
}
