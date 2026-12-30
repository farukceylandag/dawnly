package app.dawnly.ui.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import app.dawnly.core.Grid
import app.dawnly.core.Item
import kotlin.math.roundToInt

/**
 * One home page: each child carries its [Item] as its tag. A page with widgets is a grid of cells
 * standing on the bottom edge. A page of apps only is an apps screen: [heading] at the top, and under
 * it one box for each, in reading order, filling the rest of the page. [heading] is a child without an
 * item, shown on the apps screen only.
 */
@SuppressLint("ViewConstructor")
class CellGrid(
    context: Context,
    private val heading: View,
) : ViewGroup(context) {
    private val wide get() = (width - paddingLeft - paddingRight) / Grid.columns
    private val high get() = high(height)
    private val start get() = height - paddingBottom - Grid.ROWS * high
    private val mirrored get() = layoutDirection == LAYOUT_DIRECTION_RTL
    private val items get() = children().map { it.tag as Item }
    private val apps get() = items.isNotEmpty() && items.none { it.widget != null }

    init {
        addView(heading)
    }

    private fun shown(): List<View> = children().sortedWith(compareBy({ (it.tag as Item).y }, { (it.tag as Item).x }))

    /** Where each box of the apps screen goes; a last row with fewer of them shares its width out. */
    private fun boxes(
        width: Int,
        height: Int,
    ): List<Rect> {
        val count = children().size
        // Lying down there is little height, so the boxes stand in two rows.
        val lying = width > height
        val across =
            when {
                lying -> (count + 1) / 2
                count <= ONE_ACROSS -> 1
                count <= TWO_ACROSS -> 2
                count <= THREE_ACROSS -> 3
                else -> Grid.columns
            }
        val gap = dp(GAP_DP)
        val left = paddingLeft - dp(EDGE_DP)
        val wide = width - left - (paddingRight - dp(EDGE_DP))
        val top = paddingTop + heading.measuredHeight + gap
        val rows = (count + across - 1) / across
        val room = maxOf(rows, if (lying) 1 else MIN_ROWS)
        val high = (height - paddingBottom - top - (room - 1) * gap) / room
        return (0 until count).map { place ->
            val row = place / across
            val inRow = minOf(across, count - row * across)
            val boxWide = (wide - (inRow - 1) * gap) / inRow
            val column = if (mirrored) inRow - 1 - place % across else place % across
            val x = left + column * (boxWide + gap)
            val y = top + row * (high + gap)
            Rect(x, y, x + boxWide, y + high)
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private fun high(height: Int) = minOf((height - paddingTop - paddingBottom) / Grid.ROWS, dp(CELL_DP))

    /** The column and row under a point of this page. */
    fun cellAt(
        x: Float,
        y: Float,
    ): Pair<Int, Int> {
        if (apps) return boxAt(x.toInt(), y.toInt())
        val column = ((x - paddingLeft) / maxOf(wide, 1)).toInt().coerceIn(0, Grid.columns - 1)
        val row = ((y - start) / maxOf(high, 1)).toInt().coerceIn(0, Grid.ROWS - 1)
        return (if (mirrored) Grid.columns - 1 - column else column) to row
    }

    /** The cell of the box at a point of the apps screen, or [NOWHERE] between and above the boxes. */
    private fun boxAt(
        x: Int,
        y: Int,
    ): Pair<Int, Int> {
        val there = shown().getOrNull(boxes(width, height).indexOfFirst { it.contains(x, y) })?.tag as Item?
        return if (there != null) there.x to there.y else NOWHERE
    }

    /** A cell nothing stands on, for what is carried here from another page. */
    fun free(): Pair<Int, Int> {
        val cells = (0 until Grid.ROWS).flatMap { row -> (0 until Grid.columns).map { it to row } }
        return cells.lastOrNull { (column, row) -> items.none { it.covers(it.page, column, row) } } ?: (0 to 0)
    }

    override fun onMeasure(
        widthSpec: Int,
        heightSpec: Int,
    ) {
        val width = MeasureSpec.getSize(widthSpec)
        val height = MeasureSpec.getSize(heightSpec)
        heading.measure(
            MeasureSpec.makeMeasureSpec(width - paddingLeft - paddingRight, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        setMeasuredDimension(width, height)
        if (apps) {
            shown().zip(boxes(width, height)).forEach { (view, box) ->
                view.measure(
                    MeasureSpec.makeMeasureSpec(box.width(), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(box.height(), MeasureSpec.EXACTLY),
                )
            }
            return
        }
        val cellWidth = (width - paddingLeft - paddingRight) / Grid.columns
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
    }

    override fun onLayout(
        changed: Boolean,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) {
        val headed = if (apps) heading.measuredHeight else 0
        val from = paddingLeft
        heading.layout(from, paddingTop, from + heading.measuredWidth, paddingTop + headed)
        if (apps) {
            shown().zip(boxes(width, height)).forEach { (view, box) ->
                view.layout(box.left, box.top, box.right, box.bottom)
            }
            return
        }
        val first = start
        children().forEach {
            val item = it.tag as Item
            val column = if (mirrored) Grid.columns - item.x - item.width else item.x
            val x = paddingLeft + column * wide
            val y = first + item.y * high + (item.height * high - it.measuredHeight) / 2
            it.layout(x, y, x + it.measuredWidth, y + it.measuredHeight)
        }
    }

    private fun children(): List<View> = (0 until childCount).map(::getChildAt).filter { it.tag is Item }

    companion object {
        /** A row of apps: the icon, its name and a little air. */
        const val CELL_DP = 104
        val NOWHERE = -1 to -1
        private const val EDGE_DP = 4
        private const val GAP_DP = 10
        private const val MIN_ROWS = 3
        private const val ONE_ACROSS = 3
        private const val TWO_ACROSS = 12
        private const val THREE_ACROSS = 18
    }
}
