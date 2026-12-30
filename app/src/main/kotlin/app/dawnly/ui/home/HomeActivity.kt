package app.dawnly.ui.home

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.role.RoleManager
import android.appwidget.AppWidgetHostView
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.text.format.DateFormat
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.window.OnBackInvokedDispatcher
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.data.CardStore
import app.dawnly.data.HomeGesture
import app.dawnly.data.HomePart
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.Background
import app.dawnly.ui.CardViews
import app.dawnly.ui.SkyView
import app.dawnly.ui.Style
import app.dawnly.ui.chats.ChatsActivity
import app.dawnly.ui.label
import app.dawnly.ui.news.NewsPage
import app.dawnly.ui.open
import app.dawnly.ui.panel.PanelActivity
import app.dawnly.ui.photoFile
import app.dawnly.ui.redraw
import app.dawnly.ui.showWallpaperIfChosen
import app.dawnly.ui.today.TodayActivity
import app.dawnly.ui.welcome.WelcomeActivity
import app.dawnly.ui.widget.StatWidgets
import java.text.NumberFormat
import java.util.Calendar
import java.util.Date

/**
 * The home screen. Its first page holds the time, what is next and one place to ask; the user's own
 * pages of apps follow sideways. The phone's everyday apps stay at the thumb on every page.
 */
class HomeActivity : Activity() {
    private val style by lazy { Style(this) }
    private val apps by lazy { AiApps(this) }
    private val store by lazy { CardStore(this) }
    private val today by lazy { Today(this) }
    private val weather by lazy { Weather(this) }
    private val launchables by lazy { Launchables(this) }
    private lateinit var screen: LinearLayout
    private lateinit var first: ScrollView
    private val cardViews by lazy { CardViews(this, style, ::show) }
    private lateinit var pager: Pager
    private lateinit var dots: Dots
    private lateinit var sky: SkyView
    private lateinit var dock: LinearLayout
    private lateinit var pages: HomePages
    private lateinit var news: NewsPage
    private lateinit var widgets: Widgets
    private var atEnd = true
    private var atStart = true
    private var made = ""
    private val redraw =
        Runnable {
            show()
            pages.show()
            news.show()
        }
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
                    val upward =
                        atEnd && down != null && down.y - up.y > style.dp(SWIPE_DP) &&
                            -velocityY > kotlin.math.abs(velocityX)
                    if (upward) openDrawer()
                    val downward =
                        atStart && down != null && up.y - down.y > style.dp(SWIPE_DP) &&
                            velocityY > kotlin.math.abs(velocityX)
                    val pulled = downward && act(UserStore(this@HomeActivity).swipeDown)
                    return upward || pulled
                }

                // Only on empty glass: two quick taps on a widget or a button are that thing's own.
                override fun onDoubleTap(event: MotionEvent) =
                    pager.current != Pager.NEWS && !taken(window.decorView, event.rawX, event.rawY) &&
                        act(UserStore(this@HomeActivity).doubleTap)
            },
        )
    }

    /** False when the gesture is left to do nothing. */
    private fun act(gesture: HomeGesture): Boolean {
        when (gesture) {
            HomeGesture.NONE -> return false
            HomeGesture.APPS -> openDrawer()
            HomeGesture.NEWS -> pager.show(Pager.NEWS)
            HomeGesture.TODAY -> startActivity(Intent(this, TodayActivity::class.java))
            HomeGesture.ASK -> ask(talk = false)
            HomeGesture.TALK -> ask(talk = true)
        }
        return true
    }

    private fun taken(
        view: View,
        x: Float,
        y: Float,
    ): Boolean {
        val at = IntArray(2).also(view::getLocationOnScreen)
        val inside = x >= at[0] && x < at[0] + view.width && y >= at[1] && y < at[1] + view.height
        if (!inside || view.visibility != View.VISIBLE) return false
        if (view.isClickable || view is AppWidgetHostView) return true
        return view is ViewGroup && (0 until view.childCount).any { taken(view.getChildAt(it), x, y) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        made = look()
        build()
        // Back leads to the first page, and no further.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            ) { back() }
        }
        DawnlyListener.reconnect(this)
        if (savedInstanceState == null && !UserStore(this).welcomed) {
            startActivity(Intent(this, WelcomeActivity::class.java))
        }
    }

    override fun onStart() {
        super.onStart()
        widgets.start()
    }

    override fun onStop() {
        widgets.stop()
        super.onStop()
    }

    /** The answers of the widget consent and setup screens. */
    @Deprecated("The platform has no other way to hear them without a library")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) = widgets.onResult(requestCode, resultCode)

    private fun freshWeather() {
        StatWidgets.update(this)
        show()
    }

    override fun onResume() {
        StatWidgets.update(this)
        super.onResume()
        // The accent is read when a screen is made.
        if (look() != made) return recreate()
        DawnlyListener.onChange = ::showSoon
        show()
        // The other pages are out of sight: they are built once the first one is on the glass.
        pager.post {
            pages.show()
            news.show()
            news.refresh()
        }
        weather.refresh(::freshWeather)
    }

    /** Everything a screen reads once, when it is made. */
    private fun look() =
        UserStore(this).let {
            listOf(
                Style(this).accent,
                it.background,
                it.tone,
                photoFile(this).lastModified(),
                it.columns,
                it.iconSize,
                it.nameSize,
                it.iconShape,
                it.iconPack,
                it.font,
                it.oneColour,
            ).joinToString()
        }

    /** Notifications arrive in bursts, and some every second: one redraw covers them. */
    private fun showSoon() {
        screen.removeCallbacks(redraw)
        screen.postDelayed(redraw, SETTLE_MILLIS)
    }

    override fun onDestroy() {
        pages.close()
        super.onDestroy()
    }

    /** The Home button, pressed here, goes back to the first page. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pager.show(Pager.HOME)
    }

    private val onGlass by lazy { UserStore(this).background == Background.SUNRISE }

    private fun build() {
        screen = style.column()
        screen.setPadding(style.dp(16), style.dp(12), style.dp(16), style.dp(4))
        first =
            ScrollView(this).apply {
                isFillViewport = true
                isVerticalScrollBarEnabled = false
                addView(screen)
            }
        dots = Dots(this, style.ink, style.icon(R.drawable.ic_home, style.ink, HOUSE_DP))
        pager =
            Pager(this) {
                dots.show(pager.count, pager.current)
                // Glass shows what is behind it, so what is in sight is drawn again when it moves.
                // Over a picture the panes are plain frost, the same wherever they are.
                if (onGlass) {
                    pager.pageAt(pager.current)?.redraw()
                    pager.pageAt(pager.current + 1)?.redraw()
                    pager.pageAt(pager.current - 1)?.redraw()
                }
            }
        first.setOnScrollChangeListener { _, _, _, _, _ -> if (onGlass) screen.redraw() }
        news = NewsPage(this, style)
        pager.add(news.view)
        pager.add(first)
        dock = style.row()
        dock.background = style.glass(SHELF_RADIUS)
        dock.setPadding(style.dp(8), style.dp(4), style.dp(8), style.dp(4))
        val root = style.column()
        root.addView(pager, LinearLayout.LayoutParams(Style.MATCH, 0, 1f))
        root.addView(dots, LinearLayout.LayoutParams(Style.MATCH, style.dp(DOTS_DP)))
        val below = style.below(0).apply { setMargins(style.dp(16), 0, style.dp(16), 0) }
        root.addView(dock, below)
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            root.setPadding(0, bars.top, 0, bars.bottom + style.dp(12))
            insets
        }
        sky = SkyView(this)
        // Over a wallpaper or a photo the weather is thinner, so that the picture still reads.
        if (UserStore(this).background != Background.SUNRISE) sky.alpha = OVER_PICTURE
        val all = FrameLayout(this)
        // The glass ground and the page are worked out once and kept: the sky alone moves every frame.
        val ground = View(this)
        ground.background = style.backdrop()
        ground.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        root.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        all.addView(ground)
        all.addView(sky)
        all.addView(root)
        setContentView(all)
        // After the content: a screen made again keeps its old window background otherwise.
        showWallpaperIfChosen()
        widgets = Widgets(this, style) { id, width, height -> pages.addWidget(id, width, height) }
        pages = HomePages(this, style, pager, launchables, widgets)
        screen.setOnLongClickListener {
            pages.showMenu()
            true
        }
    }

    override fun onPause() {
        DawnlyListener.onChange = null
        screen.removeCallbacks(redraw)
        news.hideAgain()
        cardViews.hideAgain()
        super.onPause()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // With large text the screen scrolls; a swipe up opens the list only from its end.
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val page = pager.current
            // The news scroll up and down, and open nothing.
            atEnd =
                when (page) {
                    Pager.NEWS -> false
                    Pager.HOME -> !first.canScrollVertically(1)
                    else -> !pages.onWidget(event.x - pager.left, event.y - pager.top)
                }
            // A widget may scroll, so a pull that starts on one is the widget's own.
            atStart = if (page == Pager.HOME) !first.canScrollVertically(-1) else atEnd
        }
        // What was a swipe must not also click what it started on.
        if (swipes.onTouchEvent(event)) event.action = MotionEvent.ACTION_CANCEL
        return super.dispatchTouchEvent(event)
    }

    /** Below Android 13. */
    @Deprecated("Replaced by the back callback above")
    @Suppress("MissingSuperCall")
    @SuppressLint("GestureBackNavigation")
    override fun onBackPressed() = back()

    /** As the phone's home there is nowhere further back than the first page; opened as an app there is. */
    private fun back() {
        val roles = getSystemService(RoleManager::class.java)
        val atHome = pager.current == Pager.HOME
        if (atHome && !roles.isRoleHeld(RoleManager.ROLE_HOME)) finish() else pager.show(Pager.HOME)
    }

    private fun show() {
        val user = UserStore(this)
        val hidden = user.hiddenParts
        sky.sky = if (user.skyShown) user.skyChoice ?: weather.last()?.sky else null
        screen.removeAllViews()
        val event = today.nextEvent()
        val alarm = today.alarm()
        if (HomePart.CLOCK !in hidden) {
            screen.addView(style.clock(null, CLOCK_SP, thin = true), style.below(20))
        }
        val day = DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "EEEEdMMMM")
        screen.addView(dateLine(day))
        screen.addView(View(this), LinearLayout.LayoutParams(Style.MATCH, 0, 1f))
        if (HomePart.GREETING !in hidden) {
            screen.addView(greeting(event, alarm), style.below(18))
            latest(user).forEach { screen.addView(cardViews.view(it), style.below(10)) }
        }
        if (HomePart.CARDS !in hidden) screen.addView(tiles(event, alarm), style.below(14))
        if (HomePart.COPIED !in hidden && today.justCopied()) screen.addView(copied(), style.below(10))
        screen.addView(View(this), LinearLayout.LayoutParams(Style.MATCH, 0, 1f))
        screen.addView(shelf(HomePart.APPS !in hidden), style.below(14))
        showDock()
    }

    /** The newest notifications, under the line that counts them. */
    private fun latest(user: UserStore) = store.load().filter(user::shows).take(LATEST)

    private fun dateLine(day: String) =
        style.flow().apply {
            val date = style.clock(day, Style.Text.BODY.size)
            date.minHeight = style.dp(48)
            date.gravity = Gravity.CENTER_VERTICAL
            date.setPaddingRelative(0, 0, style.dp(16), 0)
            addView(date)
            val now = weather.last()
            val words =
                when {
                    now != null -> {
                        val degrees = NumberFormat.getIntegerInstance().format(now.degrees)
                        "$degrees°, ${getString(now.sky.label)}"
                    }

                    !weather.allowed -> {
                        getString(R.string.show_weather)
                    }

                    else -> {
                        ""
                    }
                }
            val sky = style.text(words, Style.Text.BODY, maxLines = 1)
            sky.minHeight = style.dp(48)
            sky.gravity = Gravity.CENTER_VERTICAL
            if (!weather.allowed) {
                sky.setOnClickListener {
                    requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), WEATHER_REQUEST)
                }
            }
            sky.setPaddingRelative(0, 0, style.dp(2), 0)
            addView(sky)
        }

    /** Hello, and under it the one thing worth knowing now. */
    private fun greeting(
        event: Today.Event?,
        alarm: Long?,
    ): View {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val hello =
            when (hour) {
                in MORNING -> R.string.good_morning
                in AFTERNOON -> R.string.good_afternoon
                in EVENING -> R.string.good_evening
                else -> R.string.good_night
            }
        val waiting = store.load().count(UserStore(this)::shows)
        val news =
            when {
                event != null -> getString(R.string.event_at, event.title, time(event.begin))
                waiting > 0 -> resources.getQuantityString(R.plurals.new_notifications, waiting, waiting)
                alarm != null -> getString(R.string.alarm_at, time(alarm))
                else -> getString(R.string.all_quiet)
            }
        return style.column().apply {
            addView(style.text(getString(hello), Style.Text.HEADLINE))
            addView(style.text(news, Style.Text.HEADLINE, Style.Weight.STRONG, maxLines = 2))
            setOnClickListener { openToday() }
        }
    }

    /** What is coming, and the battery where there is nothing to say: never an empty card. */
    private fun tiles(
        event: Today.Event?,
        alarm: Long?,
    ): View {
        val next =
            when {
                !today.calendarAllowed -> {
                    tile(R.string.next_event, "+", getString(R.string.allow_calendar)) {
                        requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), CALENDAR_REQUEST)
                    }
                }

                event != null -> {
                    tile(R.string.next_event, time(event.begin), event.title) { openCalendar() }
                }

                else -> {
                    null
                }
            }
        val wake =
            alarm?.let {
                val day = DateFormat.format("EEEE", it).toString()
                tile(R.string.alarm_label, time(it), day) { open(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
            }
        val cards = listOfNotNull(next, wake).toMutableList()
        if (cards.size < 2) {
            val level = NumberFormat.getPercentInstance().format(today.battery() / 100.0)
            cards += tile(R.string.battery_label, level, "") { open(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }
        }
        return style.row().apply {
            isBaselineAligned = false
            cards.forEachIndexed { at, card -> addView(card, style.filling(Style.MATCH, gap = if (at == 0) 0 else 10)) }
        }
    }

    private fun tile(
        label: Int,
        value: String,
        note: String,
        onClick: () -> Unit,
    ) = style.column().apply {
        background = style.glass(TILE_RADIUS)
        setPaddingRelative(style.dp(22), style.dp(16), style.dp(18), style.dp(16))
        addView(style.text(getString(label), Style.Text.CAPTION, Style.Weight.STRONG, style.muted))
        addView(style.figure(value))
        addView(style.text(note, Style.Text.SMALL, tint = style.muted, maxLines = 2))
        setOnClickListener { onClick() }
    }

    private fun copied() =
        style.panelRow().apply {
            val words = style.column()
            words.addView(style.text(getString(R.string.copied_title), Style.Text.BODY, Style.Weight.MEDIUM))
            addView(words, style.filling())
            val go = style.iconButton(R.drawable.ic_next, getString(R.string.widget_ask), style.accent, style.onAccent)
            go.setOnClickListener { askCopied() }
            addView(go, LinearLayout.LayoutParams(style.dp(48), style.dp(48)))
            setOnClickListener { askCopied() }
        }

    /** One pane at the thumb: the AI apps, a place to ask, the phone's everyday apps. */
    private fun shelf(withApps: Boolean) =
        style.column().apply {
            background = style.glass(SHELF_RADIUS)
            setPadding(style.dp(12), style.dp(12), style.dp(12), style.dp(12))
            val row = style.row()
            val chosen = UserStore(this@HomeActivity).chosenApps
            apps.shown(apps.targets(false), chosen).take(if (withApps) ASSISTANTS else 0).forEach { packageName ->
                val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return@forEach
                val count = if (UserStore(this@HomeActivity).dots) DawnlyListener.waiting[packageName] ?: 0 else 0
                val icon = apps.icon(packageName)
                val picture = if (count > 0) icon?.let { style.dotted(it, count) } else icon
                val cell =
                    style.appCell(apps.name(packageName), picture) { launchables.guarded(packageName) { open(launch) } }
                if (count > 0) cell.contentDescription = getString(R.string.new_in, apps.name(packageName))
                row.addView(cell, style.filling())
            }
            if (row.childCount > 0) addView(row)
            addView(askBar(), style.below(if (row.childCount > 0) 10 else 0))
        }

    private fun askBar() =
        style.panelRow().apply {
            val hint = style.text(getString(R.string.home_ask), Style.Text.BODY, tint = style.muted)
            addView(hint, style.filling())
            val chats = style.iconButton(R.drawable.ic_chats, getString(R.string.chats))
            chats.setOnClickListener { startActivity(Intent(this@HomeActivity, ChatsActivity::class.java)) }
            addView(chats, LinearLayout.LayoutParams(style.dp(48), style.dp(48)).apply { marginEnd = style.dp(8) })
            val talk =
                style.iconButton(
                    R.drawable.ic_mic,
                    getString(R.string.widget_talk),
                    style.accent,
                    style.onAccent,
                )
            talk.setOnClickListener { ask(talk = true) }
            addView(talk, LinearLayout.LayoutParams(style.dp(48), style.dp(48)))
            setOnClickListener { ask(talk = false) }
        }

    private fun showDock() =
        dock.run {
            removeAllViews()
            val web = handler(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))
            val everyday =
                listOf(
                    R.drawable.ic_phone to phone(),
                    R.drawable.ic_chat to messages(),
                    R.drawable.ic_camera to camera(),
                    R.drawable.ic_globe to web,
                )
            everyday.forEach { (glyph, packageName) ->
                val launch = packageName?.let(packageManager::getLaunchIntentForPackage) ?: return@forEach
                val square = style.square(glyph, apps.name(packageName)) { open(launch) }
                addView(square, style.filling(style.dp(56)))
            }
            val search = style.square(R.drawable.ic_search, getString(R.string.all_apps)) { openDrawer() }
            addView(search, style.filling(style.dp(56)))
        }

    private fun time(at: Long) = DateFormat.getTimeFormat(this).format(Date(at))

    private fun openCalendar() = open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))

    private fun askCopied() {
        startActivity(
            Intent(this, PanelActivity::class.java)
                .setAction(Intent.ACTION_PROCESS_TEXT)
                .putExtra(Intent.EXTRA_PROCESS_TEXT, today.copiedText()),
        )
    }

    /** The clipboard can only be seen once this window has the focus. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        // Refused for good, the phone no longer asks: only its settings page can change that.
        val refused = grantResults.firstOrNull() == PackageManager.PERMISSION_DENIED
        if (refused && permissions.none(::shouldShowRequestPermissionRationale)) {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        show()
        weather.refresh(::freshWeather)
    }

    private fun phone() = getSystemService(TelecomManager::class.java).defaultDialerPackage

    private fun messages() = Telephony.Sms.getDefaultSmsPackage(this)

    private fun camera() = handler(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

    /** The default app, or with none chosen the phone's own one rather than the system's chooser. */
    private fun handler(intent: Intent): String? {
        val preferred = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        val name = preferred?.activityInfo?.packageName
        if (name != null && packageManager.getLaunchIntentForPackage(name) != null) return name
        return packageManager
            .queryIntentActivities(intent, PackageManager.MATCH_SYSTEM_ONLY)
            .firstOrNull()
            ?.activityInfo
            ?.packageName
    }

    private fun ask(talk: Boolean) {
        startActivity(Intent(this, PanelActivity::class.java).putExtra(PanelActivity.EXTRA_TALK, talk))
    }

    private fun openToday() = startActivity(Intent(this, TodayActivity::class.java))

    private fun openDrawer() = startActivity(Intent(this, DrawerActivity::class.java))

    private companion object {
        const val SETTLE_MILLIS = 500L
        const val TILE_RADIUS = 28
        const val SHELF_RADIUS = 36
        const val HOUSE_DP = 14
        const val DOTS_DP = 20
        const val LATEST = 3
        const val ASSISTANTS = 5
        const val CALENDAR_REQUEST = 1
        const val WEATHER_REQUEST = 2
        val MORNING = 5..11
        val AFTERNOON = 12..17
        val EVENING = 18..22
        const val CLOCK_SP = 88f
        const val OVER_PICTURE = 0.25f
        const val SWIPE_DP = 96
    }
}
