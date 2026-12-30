package app.dawnly.ui

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * A full screen: the glow behind, a column that scrolls, clear of the system bars.
 * A [header] stays put above the column while it scrolls.
 */
fun Activity.showScreen(
    style: Style,
    header: View? = null,
): LinearLayout {
    val list = style.column()
    val scroll =
        ScrollView(this).apply {
            isFillViewport = true
            addView(list)
        }
    val page = style.column()
    page.background = style.backdrop()
    // Glass shows what is behind it, so it is drawn again when it moves.
    scroll.setOnScrollChangeListener { _, _, _, _, _ -> list.redraw() }
    header?.let(page::addView)
    page.addView(scroll, LinearLayout.LayoutParams(Style.MATCH, 0, 1f))
    page.setOnApplyWindowInsetsListener { _, insets ->
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
        // The top inset is on the page, so that rows never pass under the status bar.
        page.setPadding(0, bars.top, 0, 0)
        list.setPadding(style.dp(16), style.dp(12), style.dp(16), bars.bottom + style.dp(24))
        insets
    }
    setContentView(page)
    return list
}

private fun View.redraw() {
    invalidate()
    if (this is ViewGroup) for (index in 0 until childCount) getChildAt(index).redraw()
}
