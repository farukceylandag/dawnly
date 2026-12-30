package app.dawnly.ui.settings

import android.app.Activity
import android.app.UiModeManager
import android.os.Bundle
import android.widget.LinearLayout
import app.dawnly.R
import app.dawnly.data.HomePart
import app.dawnly.data.UserStore
import app.dawnly.ui.Style
import app.dawnly.ui.showScreen
import app.dawnly.ui.showSheet

/** How it all looks, and what the home screen holds. */
class LookActivity : Activity() {
    private val style by lazy { Style(this) }
    private val user by lazy { UserStore(this) }
    private lateinit var list: LinearLayout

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

        section(R.string.theme)
        choices(THEMES.map { getString(it.first) }, THEMES.indexOfFirst { it.second == user.theme }) { at ->
            user.theme = THEMES[at].second
            getSystemService(UiModeManager::class.java).setApplicationNightMode(THEMES[at].second)
            show()
        }

        section(R.string.accent)
        val swatches = style.row()
        Style.ACCENTS.indices.forEach { at ->
            val label = "${getString(R.string.accent)} ${at + 1}"
            val swatch =
                style.swatch(Style.ACCENTS[at], at == user.accent, label) {
                    user.accent = at
                    show()
                }
            swatches.addView(swatch, style.filling(style.dp(SWATCH_DP)))
        }
        list.addView(swatches, style.below(8))

        section(R.string.weather)
        toggle(R.string.weather_sky, user.skyShown) { user.skyShown = it }
        val degrees = listOf("", "C", "F")
        val names = listOf(getString(R.string.automatic), "°C", "°F")
        choices(names, degrees.indexOf(user.degrees)) { at ->
            user.degrees = degrees[at]
            // The kept reading is in the old unit.
            getSharedPreferences("weather", MODE_PRIVATE).edit().clear().apply()
            show()
        }

        section(R.string.first_page)
        HomePart.entries.forEach { part ->
            toggle(part.label, part !in user.hiddenParts) { on ->
                user.hiddenParts = if (on) user.hiddenParts - part else user.hiddenParts + part
            }
        }

        section(R.string.pages)
        toggle(R.string.app_names, user.appNames) { user.appNames = it }
        list.addView(style.link(getString(R.string.arrange_again)) { confirmArrange() }, style.below(8))
    }

    private val HomePart.label
        get() =
            when (this) {
                HomePart.CLOCK -> R.string.part_clock
                HomePart.GREETING -> R.string.part_greeting
                HomePart.CARDS -> R.string.part_cards
                HomePart.COPIED -> R.string.copied_title
                HomePart.APPS -> R.string.your_ai_apps
            }

    private fun section(title: Int) = list.addView(style.label(getString(title)), style.below(18))

    private fun toggle(
        title: Int,
        checked: Boolean,
        onChange: (Boolean) -> Unit,
    ) = list.addView(Style(this).toggle(getString(title), checked = checked, onChange = onChange), style.below(8))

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
        showSheet(style, getString(R.string.arrange_again)) { body, close ->
            body.addView(style.text(getString(R.string.arrange_warning), Style.Text.BODY), style.below(12))
            val yes =
                style.button(getString(R.string.arrange_again), drawable = R.drawable.ic_check) {
                    user.home = null
                    close()
                }
            body.addView(yes, style.below(16, height = style.dp(BUTTON_DP)))
            body.addView(
                style.button(getString(R.string.cancel), primary = false) { close() },
                style.below(4, height = style.dp(BUTTON_DP)),
            )
        }

    private companion object {
        const val SWATCH_DP = 48
        const val BUTTON_DP = 56
        val THEMES =
            listOf(
                R.string.automatic to UiModeManager.MODE_NIGHT_AUTO,
                R.string.theme_light to UiModeManager.MODE_NIGHT_NO,
                R.string.theme_dark to UiModeManager.MODE_NIGHT_YES,
            )
    }
}
