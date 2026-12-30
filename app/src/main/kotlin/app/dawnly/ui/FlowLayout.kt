package app.dawnly.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.ViewGroup
import kotlin.math.max
import kotlin.math.roundToInt

/** Lays children start to end and wraps them. */
@SuppressLint("ViewConstructor") // created in code only
class FlowLayout(
    context: Context,
) : ViewGroup(context) {
    private val gap = (GAP_DP * resources.displayMetrics.density).roundToInt()

    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val child = MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST)
        val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        for (index in 0 until childCount) getChildAt(index).measure(child, free)
        setMeasuredDimension(width, arrange(width, place = false))
    }

    override fun onLayout(
        changed: Boolean,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) {
        arrange(right - left, place = true)
    }

    /** Returns the height the children need, and positions them when [place] is set. */
    private fun arrange(
        width: Int,
        place: Boolean,
    ): Int {
        var x = 0
        var y = 0
        var line = 0
        for (index in 0 until childCount) {
            val view = getChildAt(index)
            if (x > 0 && x + view.measuredWidth > width) {
                x = 0
                y += line + gap
                line = 0
            }
            if (place) {
                val start = if (layoutDirection == LAYOUT_DIRECTION_RTL) width - x - view.measuredWidth else x
                view.layout(start, y, start + view.measuredWidth, y + view.measuredHeight)
            }
            x += view.measuredWidth + gap
            line = max(line, view.measuredHeight)
        }
        return y + line
    }

    private companion object {
        const val GAP_DP = 8
    }
}
