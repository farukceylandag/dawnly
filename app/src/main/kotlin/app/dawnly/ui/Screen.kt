package app.dawnly.ui

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import app.dawnly.ui.welcome.WelcomeActivity

/**
 * A full screen: the glow behind, a column that scrolls, clear of the system bars.
 * A [header] stays put above the column while it scrolls, a [footer] below it.
 */
fun Activity.showScreen(
    style: Style,
    header: View? = null,
    footer: View? = null,
): LinearLayout {
    val list = style.column()
    val scroll =
        ScrollView(this).apply {
            // With a name of its own, a screen made again is where it was left.
            id = android.R.id.list
            isFillViewport = true
            addView(list)
            // Rows melt away above a footer instead of being cut.
            if (footer != null) {
                isVerticalFadingEdgeEnabled = true
                setFadingEdgeLength(style.dp(32))
            }
        }
    val page = style.column()
    page.background = style.backdrop()
    // Glass shows what is behind it, so it is drawn again when it moves.
    scroll.setOnScrollChangeListener { _, _, _, _, _ -> list.redraw() }
    header?.let(page::addView)
    page.addView(scroll, LinearLayout.LayoutParams(Style.MATCH, 0, 1f))
    footer?.let { page.addView(it, style.below(0).apply { setMargins(style.dp(12), style.dp(6), style.dp(12), 0) }) }
    page.setOnApplyWindowInsetsListener { _, insets ->
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
        // The top inset is on the page, so that rows never pass under the status bar.
        page.setPadding(0, bars.top, 0, if (footer == null) 0 else bars.bottom + style.dp(8))
        val below = if (footer == null) bars.bottom + style.dp(24) else style.dp(8)
        list.setPadding(style.dp(16), style.dp(12), style.dp(16), below)
        insets
    }
    // The first run is left by its buttons, not by a stray pull.
    if (this is WelcomeActivity) setContentView(page) else setPullableContent(page)
    showWallpaperIfChosen()
    return list
}

/** Draws a view and everything in it again. */
fun View.redraw() {
    invalidate()
    if (this is ViewGroup) for (index in 0 until childCount) getChildAt(index).redraw()
}
