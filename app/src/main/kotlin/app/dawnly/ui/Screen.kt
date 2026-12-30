package app.dawnly.ui

import android.app.Activity
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView

/** A full screen: the glow behind, a column that scrolls, clear of the system bars. */
fun Activity.showScreen(style: Style): LinearLayout {
    val list = style.column()
    val scroll =
        ScrollView(this).apply {
            background = style.glow()
            isFillViewport = true
            addView(list)
            setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                // The top inset is on the scroller, so that rows never pass under the status bar.
                setPadding(0, bars.top, 0, 0)
                list.setPadding(style.dp(16), style.dp(12), style.dp(16), bars.bottom + style.dp(24))
                insets
            }
        }
    setContentView(scroll)
    return list
}
