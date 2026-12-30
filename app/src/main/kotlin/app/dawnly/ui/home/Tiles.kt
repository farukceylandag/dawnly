package app.dawnly.ui.home

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.Formatter
import android.view.View
import app.dawnly.R
import app.dawnly.data.CardStore
import app.dawnly.data.HomeTile
import app.dawnly.data.UserStore
import app.dawnly.ui.Style
import app.dawnly.ui.label
import app.dawnly.ui.open
import app.dawnly.ui.showSheet
import java.text.NumberFormat
import java.util.Date

/** The two small cards on the home screen. A tap opens what a card shows; held, it becomes another. */
class Tiles(
    private val activity: Activity,
    private val style: Style,
    private val permissions: Permissions,
    private val onChange: () -> Unit,
) {
    /** The screen asks, since it is the screen that hears the answer. */
    interface Permissions {
        fun calendar()

        fun location()
    }

    private val user = UserStore(activity)
    private val today = Today(activity)
    private val weather = Weather(activity)

    fun view(
        event: Today.Event?,
        alarm: Long?,
    ): View {
        val chosen = user.homeTiles
        val shown = chosen.mapIndexed { at, tile -> at to if (tile == HomeTile.AUTO) auto(at, event, alarm) else tile }
        // Left to itself the pair never says the same thing twice.
        val cards = if (chosen.all { it == HomeTile.AUTO }) shown.distinctBy { it.second } else shown
        return style.row().apply {
            isBaselineAligned = false
            cards.forEachIndexed { at, (slot, tile) ->
                addView(card(slot, tile, event, alarm), style.filling(Style.MATCH, gap = if (at == 0) 0 else 10))
            }
        }
    }

    /** What is coming, and the battery where there is nothing to say: never an empty card. */
    private fun auto(
        slot: Int,
        event: Today.Event?,
        alarm: Long?,
    ): HomeTile {
        val first =
            when {
                !today.calendarAllowed || event != null -> HomeTile.EVENT
                alarm != null -> HomeTile.ALARM
                else -> HomeTile.BATTERY
            }
        return when {
            slot == 0 -> first
            alarm != null && first != HomeTile.ALARM -> HomeTile.ALARM
            else -> HomeTile.BATTERY
        }
    }

    private fun card(
        slot: Int,
        tile: HomeTile,
        event: Today.Event?,
        alarm: Long?,
    ): View =
        when (tile) {
            HomeTile.EVENT -> {
                nextEvent(event)
            }

            HomeTile.ALARM -> {
                val day = alarm?.let { DateFormat.format("EEEE", it).toString() }.orEmpty()
                plain(tile.label, alarm?.let(::time) ?: NONE, day) { open(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
            }

            HomeTile.WEATHER -> {
                sky()
            }

            HomeTile.NOTIFICATIONS -> {
                val waiting = CardStore(activity).load().count(user::shows)
                plain(tile.label, NumberFormat.getIntegerInstance().format(waiting), "") {
                    open(Intent(activity, app.dawnly.ui.today.TodayActivity::class.java))
                }
            }

            HomeTile.STORAGE -> {
                val free = StatFs(Environment.getDataDirectory().path).availableBytes
                plain(tile.label, Formatter.formatShortFileSize(activity, free), "") {
                    open(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
                }
            }

            HomeTile.AUTO, HomeTile.BATTERY -> {
                val level = NumberFormat.getPercentInstance().format(today.battery() / 100.0)
                plain(R.string.battery_label, level, "") { open(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }
            }
        }.apply {
            setOnLongClickListener {
                choose(slot)
                true
            }
        }

    private fun nextEvent(event: Today.Event?) =
        when {
            !today.calendarAllowed -> {
                plain(R.string.next_event, "+", activity.getString(R.string.allow_calendar), permissions::calendar)
            }

            event != null -> {
                plain(R.string.next_event, time(event.begin), event.title, ::calendar)
            }

            else -> {
                plain(R.string.next_event, NONE, "", ::calendar)
            }
        }

    private fun sky(): View {
        if (!weather.allowed) {
            return plain(R.string.weather, "+", activity.getString(R.string.show_weather), permissions::location)
        }
        val now = weather.last()
        val degrees = now?.let { NumberFormat.getIntegerInstance().format(it.degrees) + "\u00B0" } ?: NONE
        val words = now?.let { activity.getString(it.sky.label) }.orEmpty()
        return plain(R.string.weather, degrees, words) {}
    }

    private fun plain(
        label: Int,
        value: String,
        note: String,
        onClick: () -> Unit,
    ) = style.column().apply {
        background = style.glass(RADIUS)
        setPaddingRelative(style.dp(22), style.dp(16), style.dp(18), style.dp(16))
        addView(style.text(activity.getString(label), Style.Text.CAPTION, Style.Weight.STRONG, style.muted))
        addView(style.figure(value))
        addView(style.text(note, Style.Text.SMALL, tint = style.muted, maxLines = 2))
        setOnClickListener { onClick() }
    }

    private fun choose(slot: Int) {
        val chosen = user.homeTiles
        activity.showSheet(style, activity.getString(R.string.part_cards)) { body, close ->
            HomeTile.entries.forEach { tile ->
                val choice =
                    style.choice(activity.getString(tile.label), null, tile == chosen[slot]) {
                        user.homeTiles = chosen.toMutableList().also { it[slot] = tile }
                        close()
                        onChange()
                    }
                body.addView(choice, style.below(8))
            }
        }
    }

    private fun open(intent: Intent) {
        activity.open(intent)
    }

    private fun calendar() = open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))

    private fun time(at: Long) = DateFormat.getTimeFormat(activity).format(Date(at))

    private companion object {
        const val RADIUS = 28
        const val NONE = "\u2013"
    }
}
