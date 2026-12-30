package app.dawnly.ui.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.view.View

/** Which page of how many: a dot each, the one in sight drawn long, and a house for the home page. */
@SuppressLint("ViewConstructor")
class Dots(
    context: Context,
    private val color: Int,
    private val house: Drawable,
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private var count = 0
    private var current = 0

    fun show(
        pages: Int,
        page: Int,
    ) {
        if (pages == count && page == current) return
        count = pages
        current = page
        contentDescription = "${page + 1} / $pages"
        visibility = if (pages > 1) VISIBLE else INVISIBLE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val dot = DOT_DP * density
        val gap = GAP_DP * density
        val long = 2 * dot
        val mark = house.bounds.width().toFloat()
        val widths =
            List(count) {
                if (it == Pager.HOME) {
                    mark
                } else if (it == current) {
                    long
                } else {
                    dot
                }
            }
        var left = (width - widths.sum() - (count - 1) * gap) / 2
        val top = (height - dot) / 2
        val order = 0 until count
        for (page in if (layoutDirection == LAYOUT_DIRECTION_RTL) order.reversed() else order) {
            val wide = widths[page]
            paint.color = color
            if (page != current) paint.alpha = paint.alpha / 2
            if (page == Pager.HOME) {
                canvas.save()
                canvas.translate(left, (height - mark) / 2)
                house.alpha = paint.alpha
                house.draw(canvas)
                canvas.restore()
            } else {
                canvas.drawRoundRect(left, top, left + wide, top + dot, dot / 2, dot / 2, paint)
            }
            left += wide + gap
        }
    }

    private companion object {
        const val DOT_DP = 6
        const val GAP_DP = 6
    }
}
