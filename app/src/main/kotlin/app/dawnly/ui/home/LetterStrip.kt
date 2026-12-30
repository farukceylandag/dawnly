package app.dawnly.ui.home

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.widget.LinearLayout
import app.dawnly.ui.Style

/** The first letters of the listed apps in a row: a finger run along it goes to each. */
@SuppressLint("ViewConstructor")
class LetterStrip(
    context: Context,
    private val style: Style,
    private val onLetter: (Int) -> Unit,
) : LinearLayout(context) {
    private var at = -1

    fun show(letters: List<String>) {
        removeAllViews()
        letters.forEach { letter ->
            val mark = style.text(letter, Style.Text.CAPTION, Style.Weight.STRONG)
            mark.gravity = Gravity.CENTER
            addView(mark, LayoutParams(0, style.dp(HEIGHT_DP), 1f))
        }
        visibility = if (letters.size > 1) VISIBLE else GONE
    }

    // Readers and switches reach every app through search; this is a shortcut for a finger.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            parent.requestDisallowInterceptTouchEvent(true)
            at = -1
        }
        if (childCount == 0 || width == 0) return true
        val x = if (layoutDirection == LAYOUT_DIRECTION_RTL) width - event.x else event.x
        val found = (x * childCount / width).toInt().coerceIn(0, childCount - 1)
        if (found != at) {
            at = found
            onLetter(found)
        }
        return true
    }

    private companion object {
        const val HEIGHT_DP = 32
    }
}
