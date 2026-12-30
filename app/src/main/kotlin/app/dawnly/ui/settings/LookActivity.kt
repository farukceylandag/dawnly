package app.dawnly.ui.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.LinearLayout
import android.widget.Toast
import app.dawnly.R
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

        section(R.string.saved_looks)
        val kept = style.flow()
        user.looks.forEachIndexed { at, look ->
            val name = getString(R.string.look_n, at + 1)
            val chip =
                style.chip(name, 0) {
                    user.wear(look)
                    if (user.background != Background.PHOTO) photoFile(this).delete()
                    changed()
                    recreate()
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
        section(R.string.gestures)
        gesture(R.string.swipe_down, user.swipeDown) { user.swipeDown = it }
        gesture(R.string.double_tap, user.doubleTap) { user.doubleTap = it }

        section(R.string.accent)
        val swatches = style.row()
        Style.ACCENTS.indices.forEach { at ->
            val label = getString(COLOURS[at])
            val swatch =
                style.swatch(Style.ACCENTS[at], at == user.accent, label) {
                    user.accent = at
                    show()
                }
            swatches.addView(swatch, style.filling(style.dp(SWATCH_DP)))
        }
        // One more swatch, in the colour of the phone's wallpaper, when it tells us one.
        style.wallpaperAccent()?.let { colour ->
            val from = Style.ACCENTS.size
            val label = getString(R.string.background_wallpaper)
            val swatch =
                style.swatch(colour, user.accent == from, label) {
                    user.accent = from
                    show()
                }
            swatches.addView(swatch, style.filling(style.dp(SWATCH_DP)))
        }
        list.addView(swatches, style.below(8))

        section(R.string.background)
        // The tones of glass are dots of colour; what is not a colour has a name.
        val sunrise = user.background == Background.SUNRISE
        val tones = style.row()
        Tone.entries.forEach { tone ->
            val picked = sunrise && user.tone == tone
            val swatch =
                style.swatch(getColor(tone.one), picked, getString(tone.label)) {
                    user.tone = tone
                    stand(Background.SUNRISE)
                }
            tones.addView(swatch, style.filling(style.dp(SWATCH_DP)))
        }
        list.addView(tones, style.below(8))
        val others =
            listOf(
                Background.GLASS to R.string.background_glass,
                Background.WALLPAPER to R.string.background_wallpaper,
                Background.PHOTO to R.string.background_photo,
            )
        choices(others.map { getString(it.second) }, others.indexOfFirst { it.first == user.background }) { at ->
            // A photo is chosen by picking one, also when it is already the choice.
            if (others[at].first == Background.PHOTO) pickPhoto() else stand(others[at].first)
        }
        // The phone's own wallpaper is already wherever the phone puts it.
        if (user.background == Background.SUNRISE || user.background == Background.PHOTO) {
            val lock = style.chip(getString(R.string.lock_screen), R.drawable.ic_check, false) { confirmLockScreen() }
            list.addView(style.flow().apply { addView(lock) }, style.below(8))
        }

        section(R.string.weather)
        newPane()
        toggle(R.string.weather_sky, user.skyShown) { user.skyShown = it }
        // Any sky can be picked, to keep or just to see it.
        val skies = listOf(null) + Sky.entries
        val skyNames =
            skies.map { sky ->
                getString(sky?.label ?: R.string.automatic).replaceFirstChar(Char::titlecase)
            }
        choices(skyNames, skies.indexOf(user.skyChoice)) { at ->
            user.skyChoice = skies[at]
            show()
        }
        val degrees = listOf("", "C", "F")
        val units = listOf(getString(R.string.automatic), "°C", "°F")
        choices(units, degrees.indexOf(user.degrees)) { at ->
            user.degrees = degrees[at]
            // The kept reading is in the old unit.
            getSharedPreferences("weather", MODE_PRIVATE).edit().clear().apply()
            show()
        }

        section(R.string.first_page)
        newPane()
        HomePart.entries.forEach { part ->
            toggle(part.label, part !in user.hiddenParts) { on ->
                user.hiddenParts = if (on) user.hiddenParts - part else user.hiddenParts + part
            }
        }

        section(R.string.pages)
        newPane()
        toggle(R.string.app_names, user.appNames) { user.appNames = it }
        toggle(R.string.one_colour, user.oneColour) { user.oneColour = it }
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

        val sizes = listOf(R.string.size_small, R.string.size_normal, R.string.size_large).map(::getString)
        section(R.string.icon_shape)
        choices(IconStyle.Shape.entries.map { getString(it.label) }, user.iconShape.ordinal) {
            user.iconShape = IconStyle.Shape.entries[it]
            show()
        }
        val packs = IconStyle.packs(this)
        if (packs.isNotEmpty()) {
            section(R.string.icon_pack)
            val ids = listOf("") + packs.map { it.first }
            val named = listOf(getString(R.string.automatic)) + packs.map { it.second }
            choices(named, ids.indexOf(user.iconPack)) {
                user.iconPack = ids[it]
                show()
            }
        }
        section(R.string.font)
        choices(Style.Font.entries.map { getString(it.label) }, user.font.ordinal) {
            user.font = Style.Font.entries[it]
            recreate()
        }
        section(R.string.icon_size)
        choices(sizes, user.iconSize) {
            user.iconSize = it
            show()
        }
        section(R.string.name_size)
        choices(sizes, user.nameSize) {
            user.nameSize = it
            show()
        }
        section(R.string.columns)
        choices(COLUMNS.map(Int::toString), COLUMNS.indexOf(user.columns)) { at ->
            user.columns = COLUMNS[at]
            user.home = user.home?.refit()
            show()
        }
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

    private fun gesture(
        title: Int,
        chosen: HomeGesture,
        onPick: (HomeGesture) -> Unit,
    ) {
        val named = getString(chosen.label)
        val row =
            style.link(getString(title), named) {
                showSheet(style, getString(title)) { body, close ->
                    HomeGesture.entries.forEach { each ->
                        val choice =
                            style.choice(getString(each.label), null, each == chosen) {
                                onPick(each)
                                close()
                                show()
                            }
                        body.addView(choice, style.below(8))
                    }
                }
            }
        list.addView(row, style.below(8))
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

    private fun choices(
        names: List<String>,
        chosen: Int,
        onChoose: (Int) -> Unit,
    ) {
        val style = Style(this)
        val flow = style.flow()
        names.forEachIndexed { at, name -> flow.addView(style.chip(name, 0, at == chosen) { onChoose(at) }) }
        list.addView(flow, style.below(8))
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
