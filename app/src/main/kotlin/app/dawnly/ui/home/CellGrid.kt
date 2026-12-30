package app.dawnly.ui.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import app.dawnly.core.Item
import app.dawnly.core.PAGE_COLUMNS
import app.dawnly.core.PAGE_ROWS
import kotlin.math.roundToInt

/**
 * One home page: each child carries its [Item] as its tag and fills that item's cells. The rows in
 * use sit close together at the bottom, within reach of a thumb, on one [pane].
 */
@SuppressLint("ViewConstructor")
class CellGrid(
    context: Context,
    private val pane: Drawable,
) : ViewGroup(context) {
    /** One empty row more, while something is carried over the page. */
    var roomy = false
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
            invalidate()
        }

    private val wide get() = (width - paddingLeft - paddingRight) / PAGE_COLUMNS
    private val high get() = high(height)
    private val start get() = height - paddingBottom - rows() * high
    private val mirrored get() = layoutDirection == LAYOUT_DIRECTION_RTL
    private val edge = dp(PANE_EDGE_DP)

    init {
        setWillNotDraw(false)
        pane.callback = this
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private fun high(height: Int) = minOf((height - paddingTop - paddingBottom) / PAGE_ROWS, dp(CELL_DP))

    private fun rows(): Int {
        val used = children().maxOfOrNull { (it.tag as Item).run { y + this.height } } ?: 0
        return (used + if (roomy) 1 else 0).coerceIn(1, PAGE_ROWS)
    }

    /** The column and row under a point of this page. */
    fun cellAt(
        x: Float,
        y: Float,
    ): Pair<Int, Int> {
        val column = ((x - paddingLeft) / maxOf(wide, 1)).toInt().coerceIn(0, PAGE_COLUMNS - 1)
        val row = ((y - start) / maxOf(high, 1)).toInt().coerceIn(0, PAGE_ROWS - 1)
        return (if (mirrored) PAGE_COLUMNS - 1 - column else column) to row
    }

    override fun onDraw(canvas: Canvas) {
        // A widget brings its own ground, and glass on glass reads as a mistake.
        if (childCount == 0 || children().any { (it.tag as Item).widget != null }) return
        canvas.save()
        canvas.translate((paddingLeft - edge).toFloat(), (start - edge).toFloat())
        pane.setBounds(0, 0, width - paddingLeft - paddingRight + 2 * edge, rows() * high + 2 * edge)
        pane.draw(canvas)
        canvas.restore()
    }

    override fun onMeasure(
        widthSpec: Int,
        heightSpec: Int,
    ) {
        val width = MeasureSpec.getSize(widthSpec)
        val height = MeasureSpec.getSize(heightSpec)
        val cellWidth = (width - paddingLeft - paddingRight) / PAGE_COLUMNS
        val cellHeight = high(height)
        children().forEach {
            val item = it.tag as Item
            // A widget fills its cells; an icon and its name stay together in the middle of one.
            val mode = if (item.widget != null) MeasureSpec.EXACTLY else MeasureSpec.AT_MOST
            it.measure(
                MeasureSpec.makeMeasureSpec(cellWidth * item.width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(cellHeight * item.height, mode),
            )
        }
        setMeasuredDimension(width, height)
    }

    override fun onLayout(
        changed: Boolean,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) {
        val first = start
        children().forEach {
            val item = it.tag as Item
            val column = if (mirrored) PAGE_COLUMNS - item.x - item.width else item.x
            val x = paddingLeft + column * wide
            val y = first + item.y * high + (item.height * high - it.measuredHeight) / 2
            it.layout(x, y, x + it.measuredWidth, y + it.measuredHeight)
        }
    }

    private fun children(): List<View> = (0 until childCount).map(::getChildAt)

    companion object {
        /** A row of apps: the icon, its name and a little air. */
        const val CELL_DP = 104
        private const val PANE_EDGE_DP = 8
    }
}
