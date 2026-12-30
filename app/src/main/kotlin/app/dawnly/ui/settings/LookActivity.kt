package app.dawnly.ui.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import app.dawnly.R
import app.dawnly.ai.AiApps
import app.dawnly.core.Sky
import app.dawnly.core.refit
import app.dawnly.data.HomeGesture
import app.dawnly.data.HomePart
import app.dawnly.data.UserStore
import app.dawnly.ui.Background
import app.dawnly.ui.Style
import app.dawnly.ui.Tone
import app.dawnly.ui.home.IconStyle
import app.dawnly.ui.home.Weather
import app.dawnly.ui.keepPhoto
import app.dawnly.ui.label
import app.dawnly.ui.photoFile
import app.dawnly.ui.setLockScreen
import app.dawnly.ui.showScreen
import app.dawnly.ui.showSheet
import app.dawnly.ui.unlockThen
import app.dawnly.ui.widget.StatWidgets
import app.dawnly.ui.widget.TodayWidget
import kotlin.concurrent.thread

/** How it all looks, and what the home screen holds. */
class LookActivity : Activity() {
    private val style by lazy { Style(this) }
    private val user by lazy { UserStore(this) }
    private lateinit var list: LinearLayout
    private lateinit var pane: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = showScreen(style)
        show()
    }

    private fun show() {
        // The accent may just have changed.
        val style = Style(this)
        list.removeAllViews()
        list.addView(style.text(getString(R.string.look), Style.Text.DISPLAY, Style.Weight.STRONG))
        list.addView(preview(style), style.below(14))
        grounds(style)
        colours(style)
        icons(style)
        firstPage(style)
        weather(style)
        fonts(style)
        savedLooks(style)
    }

    /** The clock and the AI apps as the home screen will draw them. */
    private fun preview(style: Style): View {
        val box = style.column()
        box.background = style.glass(PREVIEW_RADIUS)
        box.setPadding(style.dp(20), style.dp(14), style.dp(20), style.dp(18))
        if (HomePart.CLOCK !in user.hiddenParts) box.addView(style.clock(null, PREVIEW_SP, thin = true))
        val apps = AiApps(this)
        val look = IconStyle(this)
        val row = style.row()
        apps
            .shown(apps.targets(false), user.chosenApps)
            .take(
                if (HomePart.APPS in
                    user.hiddenParts
                ) {
                    0
                } else {
                    PREVIEW_APPS
                },
            ).forEach { name ->
                val app = packageManager.getLaunchIntentForPackage(name)?.component ?: return@forEach
                val icon = apps.icon(name) ?: return@forEach
                val face = ImageView(this)
                face.setImageDrawable(look.apply(app, icon))
                val size = (style.dp(PREVIEW_ICON_DP) * SCALES[user.iconSize]).toInt()
                row.addView(face, LinearLayout.LayoutParams(size, size).apply { marginEnd = style.dp(14) })
            }
        row.addView(View(this), style.filling())
        val mic = style.iconButton(R.drawable.ic_mic, "", style.accent, style.onAccent)
        mic.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        row.addView(mic, LinearLayout.LayoutParams(style.dp(48), style.dp(48)))
        box.addView(row, style.below(10))
        return box
    }

    /** One picker for what stands behind: the tones of glass, then clear glass, the wallpaper or a photo. */
    private fun grounds(style: Style) {
        section(R.string.background)
        newPane()
        val sunrise = user.background == Background.SUNRISE
        val tones =
            Tone.entries.map { tone ->
                val colours = intArrayOf(getColor(tone.top), getColor(tone.middle), getColor(tone.bottom))
                val picked = sunrise && user.tone == tone
                style.sample(getString(tone.label), colours, 0, picked) {
                    user.tone = tone
                    stand(Background.SUNRISE)
                }
            }
        val others =
            listOf(
                Triple(Background.GLASS, R.string.background_glass, 0),
                Triple(Background.WALLPAPER, R.string.background_wallpaper, R.drawable.ic_home),
                Triple(Background.PHOTO, R.string.background_photo, R.drawable.ic_camera),
            ).map { (background, name, glyph) ->
                style.sample(getString(name), CLEAR_SAMPLE, glyph, user.background == background) {
                    // A photo is chosen by picking one, also when it is already the choice.
                    if (background == Background.PHOTO) pickPhoto() else stand(background)
                }
            }
        val grid = style.column()
        (tones + others).chunked(SAMPLES).forEach { line ->
            val row = style.row()
            row.gravity = Gravity.TOP
            line.forEach { row.addView(it, style.filling()) }
            repeat(SAMPLES - line.size) { row.addView(View(this), style.filling()) }
            grid.addView(row, style.below(if (grid.childCount == 0) 0 else 12))
        }
        pane.addView(style.block(grid))
        // The phone's own wallpaper is already wherever the phone puts it.
        if (user.background == Background.SUNRISE || user.background == Background.PHOTO) {
            with(style) { pane.row(link(getString(R.string.lock_screen)) { confirmLockScreen() }) }
        }
    }

    private fun colours(style: Style) {
        section(R.string.accent)
        newPane()
        val swatches = style.row()
        val offered =
            Style.ACCENTS.mapIndexed { at, colour -> colour to getString(COLOURS[at]) } +
                // One more swatch, in the colour of the phone's wallpaper, when it tells us one.
                listOfNotNull(style.wallpaperAccent()?.let { it to getString(R.string.background_wallpaper) })
        offered.forEachIndexed { at, (colour, name) ->
            val swatch =
                style.swatch(colour, user.accent == at, name) {
                    user.accent = at
                    show()
                }
            swatches.addView(swatch, style.filling(style.dp(SWATCH_DP)))
        }
        pane.addView(style.block(swatches))
    }

    private fun icons(style: Style) {
        section(R.string.pages)
        newPane()
        val sizes = listOf(R.string.size_small, R.string.size_normal, R.string.size_large).map(::getString)
        val shapes = IconStyle.Shape.entries.map { getString(it.label) }
        part(
            style,
            R.string.icon_shape,
            shapes,
            user.iconShape.ordinal,
        ) { user.iconShape = IconStyle.Shape.entries[it] }
        part(style, R.string.icon_size, sizes, user.iconSize) { user.iconSize = it }
        part(style, R.string.name_size, sizes, user.nameSize) { user.nameSize = it }
        part(style, R.string.columns, COLUMNS.map(Int::toString), COLUMNS.indexOf(user.columns)) { at ->
            user.columns = COLUMNS[at]
            user.home = user.home?.refit()
        }
        val packs = IconStyle.packs(this)
        if (packs.isNotEmpty()) {
            val ids = listOf("") + packs.map { it.first }
            val named = listOf(getString(R.string.automatic)) + packs.map { it.second }
            pick(style, R.string.icon_pack, named, ids.indexOf(user.iconPack)) { user.iconPack = ids[it] }
        }
        toggle(R.string.app_names, user.appNames) { user.appNames = it }
        toggle(R.string.one_colour, user.oneColour) {
            user.oneColour = it
            show()
        }
        toggle(R.string.icon_dots, user.dots) { user.dots = it }
        toggle(R.string.lock_hidden, user.lockHidden) { on ->
            if (on) {
                user.lockHidden = true
            } else {
                // Taking the lock off takes the lock.
                show()
                unlockThen {
                    user.lockHidden = false
                    show()
                }
            }
        }
        with(style) { pane.row(link(getString(R.string.arrange_again)) { confirmArrange() }) }
    }

    private fun firstPage(style: Style) {
        section(R.string.first_page)
        newPane()
        HomePart.entries.forEach { part ->
            toggle(part.label, part !in user.hiddenParts) { on ->
                user.hiddenParts = if (on) user.hiddenParts - part else user.hiddenParts + part
                show()
            }
        }
        section(R.string.gestures)
        newPane()
        val gestures = HomeGesture.entries.map { getString(it.label) }
        pick(style, R.string.swipe_down, gestures, user.swipeDown.ordinal) { user.swipeDown = HomeGesture.entries[it] }
        pick(style, R.string.double_tap, gestures, user.doubleTap.ordinal) { user.doubleTap = HomeGesture.entries[it] }
    }

    private fun weather(style: Style) {
        section(R.string.weather)
        newPane()
        toggle(R.string.weather_sky, user.skyShown) {
            user.skyShown = it
            show()
        }
        // Any sky can be picked, to keep or just to see it.
        val skies = listOf(null) + Sky.entries
        val names = skies.map { getString(it?.label ?: R.string.automatic).replaceFirstChar(Char::titlecase) }
        pick(style, R.string.weather, names, skies.indexOf(user.skyChoice)) { user.skyChoice = skies[it] }
        val degrees = listOf("", "C", "F")
        val units = listOf(getString(R.string.automatic), "°C", "°F")
        val choose =
            style.segments(units, degrees.indexOf(user.degrees)) { at ->
                user.degrees = degrees[at]
                // The kept reading is in the old unit.
                getSharedPreferences("weather", MODE_PRIVATE).edit().clear().apply()
                show()
            }
        pane.addView(style.block(choose))
    }

    private fun fonts(style: Style) {
        section(R.string.font)
        newPane()
        val names = Style.Font.entries.map { getString(it.label) }
        val choose =
            style.segments(names, user.font.ordinal, 2) {
                user.font = Style.Font.entries[it]
                recreate()
            }
        pane.addView(style.block(choose))
    }

    private fun savedLooks(style: Style) {
        section(R.string.saved_looks)
        val kept = style.flow()
        user.looks.forEachIndexed { at, look ->
            val chip =
                style.chip(getString(R.string.look_n, at + 1), 0) {
                    user.wear(look)
                    if (user.background != Background.PHOTO) photoFile(this).delete()
                    changed()
                }
            chip.setOnLongClickListener {
                confirm(R.string.delete, R.string.delete_look) {
                    user.looks = user.looks.filterIndexed { index, _ -> index != at }
                    show()
                }
                true
            }
            kept.addView(chip)
        }
        val save =
            style.chip(getString(R.string.save_look), R.drawable.ic_add) {
                user.looks = user.looks + user.look()
                show()
            }
        kept.addView(save)
        list.addView(kept, style.below(8))
    }

    /** A named row of equal choices inside the pane. */
    private fun part(
        style: Style,
        title: Int,
        names: List<String>,
        chosen: Int,
        onChoose: (Int) -> Unit,
    ) {
        val choose =
            style.segments(names, chosen) {
                onChoose(it)
                show()
            }
        pane.addView(style.block(choose, getString(title)))
    }

    /** A row that says what is chosen and opens the other choices: for lists too long to lay out. */
    private fun pick(
        style: Style,
        title: Int,
        names: List<String>,
        chosen: Int,
        onChoose: (Int) -> Unit,
    ) {
        val row =
            style.link(getString(title), names.getOrElse(chosen) { names[0] }) {
                showSheet(style, getString(title)) { body, close ->
                    names.forEachIndexed { at, name ->
                        val choice =
                            style.choice(name, null, at == chosen) {
                                onChoose(at)
                                close()
                                show()
                            }
                        body.addView(choice, style.below(8))
                    }
                }
            }
        with(style) { pane.row(row) }
    }

    private fun stand(background: Background) {
        user.background = background
        photoFile(this).delete()
        changed()
    }

    private fun changed() {
        choices++
        StatWidgets.update(this)
        TodayWidget.update(this)
        recreate()
    }

    private fun pickPhoto() {
        val pick =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*")
            } else {
                Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
            }
        try {
            startActivityForResult(pick, PHOTO_REQUEST)
        } catch (_: ActivityNotFoundException) {
            photoFailed()
        }
    }

    @Deprecated("The platform has no other way to hear them without a library")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        val picked = data?.data ?: return
        if (requestCode != PHOTO_REQUEST || resultCode != RESULT_OK) return
        val before = choices
        thread {
            val kept = keepPhoto(applicationContext, picked)
            runOnUiThread {
                if (kept && choices == before) {
                    user.background = Background.PHOTO
                    recreate()
                } else if (!kept) {
                    photoFailed()
                }
            }
        }
    }

    /** Counts picks of another background, so that a slow photo copy does not undo one. */
    private var choices = 0

    private fun photoFailed() = Toast.makeText(this, R.string.photo_failed, Toast.LENGTH_LONG).show()

    private val HomePart.label
        get() =
            when (this) {
                HomePart.CLOCK -> R.string.part_clock
                HomePart.GREETING -> R.string.part_greeting
                HomePart.CARDS -> R.string.part_cards
                HomePart.COPIED -> R.string.part_copied
                HomePart.APPS -> R.string.part_apps
            }

    private fun newPane() {
        pane = style.pane()
        list.addView(pane, style.below(8))
    }

    private fun section(title: Int) = list.addView(style.label(getString(title)), style.below(18))

    private fun toggle(
        title: Int,
        checked: Boolean,
        onChange: (Boolean) -> Unit,
    ) = with(Style(this)) {
        // A fresh one: the accent may have been changed on this very screen.
        pane.row(toggle(getString(title), checked = checked, onChange = onChange))
    }

    /** Lays the pages out afresh, which throws away what was arranged by hand: so it asks. */
    private fun confirmArrange() =
        confirm(R.string.arrange_again, R.string.arrange_warning) {
            user.home = null
        }

    /** The old picture cannot be read back, so this asks too. */
    private fun confirmLockScreen() =
        confirm(R.string.lock_screen, R.string.lock_screen_warning) {
            val sky = if (user.skyShown) user.skyChoice ?: Weather(this).last()?.sky else null
            setLockScreen(sky) { set ->
                val said = if (set) R.string.lock_screen_done else R.string.lock_screen_failed
                Toast.makeText(applicationContext, said, Toast.LENGTH_SHORT).show()
            }
        }

    private fun confirm(
        title: Int,
        warning: Int,
        action: () -> Unit,
    ) = showSheet(style, getString(title)) { body, close ->
        body.addView(style.text(getString(warning), Style.Text.BODY), style.below(12))
        val yes =
            style.button(getString(title), drawable = R.drawable.ic_check) {
                action()
                close()
            }
        body.addView(yes, style.below(16))
        body.addView(style.button(getString(R.string.cancel), primary = false) { close() }, style.below(4))
    }

    private companion object {
        val COLUMNS = listOf(4, 5)
        const val SWATCH_DP = 48
        const val SAMPLES = 4
        const val PREVIEW_RADIUS = 28
        const val PREVIEW_SP = 40f
        const val PREVIEW_APPS = 4
        const val PREVIEW_ICON_DP = 40
        val SCALES = floatArrayOf(0.85f, 1f, 1.15f)
        val CLEAR_SAMPLE = intArrayOf(0xF2FFFFFF.toInt(), 0x80D9D2FF.toInt())
        const val PHOTO_REQUEST = 1
        val COLOURS =
            intArrayOf(
                R.string.colour_lime,
                R.string.colour_amber,
                R.string.colour_sky,
                R.string.colour_rose,
                R.string.colour_violet,
            )
    }
}
