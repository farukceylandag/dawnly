package app.dawnly.ui.home

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.view.ViewGroup
import app.dawnly.core.Item
import app.dawnly.core.PAGE_COLUMNS
import app.dawnly.core.PAGE_ROWS

/** One home page: each child carries its [Item] as its tag and fills that item's cells. */
@SuppressLint("ViewConstructor")
class CellGrid(
    context: Context,
) : ViewGroup(context) {
    private val wide get() = (width - paddingLeft - paddingRight) / PAGE_COLUMNS
    private val high get() = (height - paddingTop - paddingBottom) / PAGE_ROWS
    private val mirrored get() = layoutDirection == LAYOUT_DIRECTION_RTL

    /** The column and row under a point of this page. */
    fun cellAt(
        x: Float,
        y: Float,
    ): Pair<Int, Int> {
        val column = ((x - paddingLeft) / maxOf(wide, 1)).toInt().coerceIn(0, PAGE_COLUMNS - 1)
        val row = ((y - paddingTop) / maxOf(high, 1)).toInt().coerceIn(0, PAGE_ROWS - 1)
        return (if (mirrored) PAGE_COLUMNS - 1 - column else column) to row
    }

    override fun onMeasure(
        widthSpec: Int,
        heightSpec: Int,
    ) {
        val width = MeasureSpec.getSize(widthSpec)
        val height = MeasureSpec.getSize(heightSpec)
        val cellWidth = (width - paddingLeft - paddingRight) / PAGE_COLUMNS
        val cellHeight = (height - paddingTop - paddingBottom) / PAGE_ROWS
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
        children().forEach {
            val item = it.tag as Item
            val column = if (mirrored) PAGE_COLUMNS - item.x - item.width else item.x
            val x = paddingLeft + column * wide
            val y = paddingTop + item.y * high + (item.height * high - it.measuredHeight) / 2
            it.layout(x, y, x + it.measuredWidth, y + it.measuredHeight)
        }
    }

    private fun children(): List<View> = (0 until childCount).map(::getChildAt)
}
