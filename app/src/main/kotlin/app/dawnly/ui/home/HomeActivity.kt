package app.dawnly.ui.home

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.role.RoleManager
import android.appwidget.AppWidgetHostView
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.AnimationDrawable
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.window.OnBackInvokedDispatcher
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.core.Sky
import app.dawnly.data.CardStore
import app.dawnly.data.HomeGesture
import app.dawnly.data.HomePart
import app.dawnly.data.UserStore
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.Background
import app.dawnly.ui.CardViews
import app.dawnly.ui.PullScroll
import app.dawnly.ui.SWIPEABLE
import app.dawnly.ui.SkyView
import app.dawnly.ui.Style
import app.dawnly.ui.chats.ChatsActivity
import app.dawnly.ui.label
import app.dawnly.ui.moving
import app.dawnly.ui.news.NewsPage
import app.dawnly.ui.open
import app.dawnly.ui.panel.PanelActivity
import app.dawnly.ui.photoFile
import app.dawnly.ui.redraw
import app.dawnly.ui.showWallpaperIfChosen
import app.dawnly.ui.today.TodayActivity
import app.dawnly.ui.welcome.WelcomeActivity
import app.dawnly.ui.widget.StatWidgets
import app.dawnly.ui.widget.frames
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
    private lateinit var head: LinearLayout
    private lateinit var feed: LinearLayout
    private lateinit var foot: LinearLayout
    private val cardViews by lazy { CardViews(this, style, ::show) }
    private lateinit var pager: Pager
    private lateinit var dots: Dots
    private lateinit var sky: SkyView
    private lateinit var dock: LinearLayout
    private lateinit var pages: HomePages
    private lateinit var news: NewsPage
    private lateinit var appList: AppsPage
    private lateinit var widgets: Widgets
    private var atEnd = true
    private var atStart = true
    private var made = ""
    private val redraw =
        Runnable {
            show()
            pages.show()
            if (pager.current == Pager.NEWS) news.show()
            appList.showDots()
        }
    private var seen = Pager.HOME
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
                    if (upward) openApps()
                    val downward =
                        atStart && down != null && up.y - down.y > style.dp(SWIPE_DP) &&
                            velocityY > kotlin.math.abs(velocityX)
                    val pulled = downward && act(UserStore(this@HomeActivity).swipeDown)
                    return upward || pulled
                }

                // Only on empty glass: two quick taps on a widget or a button are that thing's own.
                override fun onDoubleTap(event: MotionEvent) =
                    pager.current != Pager.NEWS && pager.current != Pager.APPS &&
                        !taken(window.decorView, event.rawX, event.rawY) &&
                        act(UserStore(this@HomeActivity).doubleTap)
            },
        )
    }

    /** False when the gesture is left to do nothing. */
    private fun act(gesture: HomeGesture): Boolean {
        when (gesture) {
            HomeGesture.NONE -> return false
            HomeGesture.APPS -> openApps()
            HomeGesture.NEWS -> pager.post { pager.show(Pager.NEWS) }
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
        // Unlocked hidden apps are not left open behind whatever comes next.
        appList.closeHidden()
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
        pager.post(startList)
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PAGE, pager.current)
    }

    /** A new look makes the screen again; it comes back to the page it was on. */
    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        val page = savedInstanceState.getInt(PAGE, Pager.HOME)
        pager.post {
            pager.post { pager.show(page, smooth = false) }
        }
    }

    override fun onDestroy() {
        pages.close()
        super.onDestroy()
    }

    /** The Home button, pressed here, goes back to the first page. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        appList.closeHidden()
        pager.show(Pager.HOME)
    }

    private val startList = Runnable { appList.start() }

    private val onGlass by lazy { UserStore(this).background == Background.SUNRISE }

    private fun build() {
        screen = style.column()
        // The page takes the focus first, so that no field brings the keyboard up by itself.
        screen.isFocusableInTouchMode = true
        screen.setPadding(style.dp(16), style.dp(12), style.dp(16), style.dp(4))
        head = style.column()
        feed = style.column()
        feed.gravity = Gravity.CENTER_VERTICAL
        foot = style.column()
        first =
            PullScroll(this, screen, ::askAgain).apply {
                isFillViewport = true
                isVerticalScrollBarEnabled = false
                isVerticalFadingEdgeEnabled = true
                setFadingEdgeLength(style.dp(24))
                addView(feed)
            }
        screen.addView(head)
        screen.addView(first, LinearLayout.LayoutParams(Style.MATCH, 0, 1f))
        screen.addView(foot)
        dots = Dots(this, style.ink, style.icon(R.drawable.ic_home, style.ink, HOUSE_DP))
        pager =
            Pager(this) {
                dots.show(pager.count, pager.current)
                if (pager.current != seen) {
                    if (seen == Pager.APPS) appList.clear()
                    seen = pager.current
                    if (seen == Pager.NEWS) {
                        news.show()
                        news.refresh()
                    }
                }
                // Glass shows what is behind it, so what is in sight is drawn again when it moves.
                // Over a picture the panes are plain frost, the same wherever they are.
                if (onGlass) {
                    pager.pageAt(pager.current)?.redraw()
                    pager.pageAt(pager.current + 1)?.redraw()
                    pager.pageAt(pager.current - 1)?.redraw()
                }
            }
        first.setOnScrollChangeListener { _, _, _, _, _ -> if (onGlass) feed.redraw() }
        news = NewsPage(this, style)
        pager.add(news.view)
        pager.add(screen)
        appList = AppsPage(this, style, launchables) { pages.show() }
        pager.add(appList.view)
        pager.isHeld = { onCard(it) || (pager.current == Pager.APPS && appList.holds(it)) }
        pager.passEdge = Pager.NEWS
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
        pages = HomePages(this, style, pager, launchables, widgets) { appList.appsChanged() }
        listOf(screen, feed).forEach { view ->
            view.setOnLongClickListener {
                pages.showMenu()
                true
            }
        }
    }

    override fun onPause() {
        DawnlyListener.onChange = null
        screen.removeCallbacks(redraw)
        pager.removeCallbacks(startList)
        appList.stop()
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
                    Pager.NEWS, Pager.APPS -> false
                    Pager.HOME -> !inList(event) || !first.canScrollVertically(1)
                    else -> !pages.onWidget(event.x - pager.left, event.y - pager.top)
                }
            // A widget may scroll, so a pull that starts on one is the widget's own.
            atStart = if (page == Pager.HOME) !inList(event) else atEnd
        }
        // What was a swipe must not also click what it started on.
        if (swipes.onTouchEvent(event)) event.action = MotionEvent.ACTION_CANCEL
        return super.dispatchTouchEvent(event)
    }

    private fun askAgain() {
        style.refill(screen) {
            news.refresh(atOnce = true)
            show()
            // A newer reading must not rebuild the page while it is still coming down.
            weather.refresh({ screen.postDelayed(::freshWeather, REBUILD_MILLIS) }, atOnce = true)
            listOf(head, feed, foot).flatMap { part -> (0 until part.childCount).map(part::getChildAt) }
        }
    }

    private fun within(
        view: View,
        event: MotionEvent,
    ) = Rect().let { view.getGlobalVisibleRect(it) && it.contains(event.rawX.toInt(), event.rawY.toInt()) }

    private fun inList(event: MotionEvent) = within(first, event)

    private fun onCard(event: MotionEvent) =
        pager.current == Pager.HOME &&
            inList(event) &&
            (0 until feed.childCount)
                .map(feed::getChildAt)
                .any { it.tag == SWIPEABLE && within(it, event) }

    /** Below Android 13. */
    @Deprecated("Replaced by the back callback above")
    @Suppress("MissingSuperCall")
    @SuppressLint("GestureBackNavigation")
    override fun onBackPressed() = back()

    /** As the phone's home there is nowhere further back than the first page; opened as an app there is. */
    private fun back() {
        val roles = getSystemService(RoleManager::class.java)
        if (pager.current == Pager.APPS && appList.clear()) return
        val atHome = pager.current == Pager.HOME
        if (atHome && !roles.isRoleHeld(RoleManager.ROLE_HOME)) finish() else pager.show(Pager.HOME)
    }

    private fun show() {
        if (feed.moving() || foot.moving()) return showSoon()
        val user = UserStore(this)
        val hidden = user.hiddenParts
        sky.sky = if (user.skyShown) user.skyChoice ?: weather.last()?.sky else null
        listOf(head, feed, foot).forEach { it.removeAllViews() }
        val event = today.nextEvent()
        val alarm = today.alarm()
        head.addView(skyCard(HomePart.CLOCK !in hidden), style.below(16))
        val greeted = HomePart.GREETING !in hidden
        if (greeted) feed.addView(greeting(event, alarm), style.below(18))
        if (HomePart.CARDS !in hidden) feed.addView(tiles.view(event, alarm), style.below(14))
        if (HomePart.COPIED !in hidden && today.justCopied()) feed.addView(copied(), style.below(10))
        if (greeted) latest(user).forEach { feed.addView(cardViews.view(it), style.below(10)) }
        foot.addView(shelf(HomePart.APPS !in hidden), style.below(10))
        showDock()
    }

    /** The notifications, newest first, under the line that counts them. */
    private fun latest(user: UserStore) = store.load().filter(user::shows).take(MOST_CARDS)

    /** The time and the day, and beside them what the sky is doing. */
    private fun skyCard(clock: Boolean) =
        style.row().apply {
            background = style.glass(SHELF_RADIUS)
            setPadding(style.dp(20), style.dp(14), style.dp(16), style.dp(14))
            val moment = style.column()
            if (clock) moment.addView(style.clock(null, CLOCK_SP, thin = true))
            val day = DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "EEEEdMMMM")
            moment.addView(style.clock(day, Style.Text.BODY.size))
            addView(moment, style.filling())
            val now = weather.last()
            if (now != null) {
                val degrees = NumberFormat.getIntegerInstance().format(now.degrees)
                val words = getString(now.sky.label).replaceFirstChar(Char::titlecase)
                addView(sky(now.sky, "$degrees°", words))
            } else if (!weather.allowed) {
                val ask = style.text(getString(R.string.show_weather), Style.Text.BODY, maxLines = 2)
                ask.minHeight = style.dp(48)
                ask.gravity = Gravity.CENTER_VERTICAL
                ask.setOnClickListener {
                    requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), WEATHER_REQUEST)
                }
                addView(ask)
            }
        }

    /** The sign for the weather, moving as the weather does, over the degrees. */
    private fun sky(
        kind: Sky,
        degrees: String,
        words: String,
    ) = style.column().apply {
        gravity = Gravity.CENTER_HORIZONTAL
        val moving = AnimationDrawable()
        kind.frames.forEach { moving.addFrame(style.icon(it, style.ink, SKY_DP), FRAME_MILLIS) }
        val sign = ImageView(context)
        sign.setImageDrawable(moving)
        sign.scaleType = ImageView.ScaleType.FIT_CENTER
        if (ValueAnimator.areAnimatorsEnabled()) sign.post { moving.start() }
        addView(sign, LinearLayout.LayoutParams(style.dp(SKY_DP), style.dp(SKY_DP)))
        addView(style.text(degrees, Style.Text.HEADLINE, Style.Weight.STRONG, maxLines = 1))
        addView(style.text(words, Style.Text.CAPTION, maxLines = 1))
        contentDescription = "$words, $degrees"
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
            val search =
                style.square(R.drawable.ic_search, getString(R.string.all_apps)) {
                    openApps()
                    appList.type()
                }
            addView(search, style.filling(style.dp(56)))
        }

    private val tiles by lazy {
        val permissions =
            object : Tiles.Permissions {
                override fun calendar() =
                    requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), CALENDAR_REQUEST)

                override fun location() =
                    requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), WEATHER_REQUEST)
            }
        Tiles(this, style, permissions, ::show)
    }

    private fun time(at: Long) = DateFormat.getTimeFormat(this).format(Date(at))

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
        if (requestCode == AppsPage.CONTACTS_REQUEST) return appList.onContactsAnswer(grantResults)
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

    private fun openApps() = pager.post { pager.show(Pager.APPS) }

    private companion object {
        const val PAGE = "page"
        const val SETTLE_MILLIS = 500L
        const val SHELF_RADIUS = 36
        const val HOUSE_DP = 14
        const val DOTS_DP = 20

        // ponytail: every card is a view; a recycling list if more than these are ever wanted here.
        const val MOST_CARDS = 50
        const val ASSISTANTS = 5
        const val CALENDAR_REQUEST = 1
        const val WEATHER_REQUEST = 2
        val MORNING = 5..11
        val AFTERNOON = 12..17
        val EVENING = 18..22
        const val CLOCK_SP = 64f
        const val SKY_DP = 52
        const val FRAME_MILLIS = 450
        const val REBUILD_MILLIS = 700L
        const val OVER_PICTURE = 0.25f
        const val SWIPE_DP = 96
    }
}
