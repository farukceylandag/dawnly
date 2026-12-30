package app.dawnly.ui.home

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.HorizontalScrollView
import android.widget.LinearLayout

/** Pages side by side that follow the finger and come to rest on one of them. */
@SuppressLint("ViewConstructor")
class Pager(
    context: Context,
    private val onMoved: () -> Unit,
) : HorizontalScrollView(context) {
    private val row = LinearLayout(context)
    private var flung = false
    private var resting = HOME
    private var downX = 0f

    val count get() = row.childCount

    /** Whether a touch starts on something that is dragged sideways itself. */
    var isHeld: (MotionEvent) -> Boolean = { false }
    private var held = false

    /** The page whose outer edge leaves a drag to the card under it. */
    var passEdge = -1

    /** The page most in sight. In a right to left layout page 0 is the rightmost one. */
    val current: Int
        get() {
            if (width == 0) return resting
            val slot = ((scrollX + width / 2) / width).coerceIn(0, maxOf(count - 1, 0))
            return mirrored(slot)
        }

    init {
        isFillViewport = true
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        addView(row)
        setOnScrollChangeListener { _, _, _, _, _ -> onMoved() }
    }

    fun pageAt(index: Int): View? = row.getChildAt(index)

    fun add(page: View) = row.addView(page, LinearLayout.LayoutParams(width, LayoutParams.MATCH_PARENT))

    /** Drops the pages from [index] on. */
    fun cut(index: Int) {
        if (index < row.childCount) row.removeViews(index, row.childCount - index)
    }

    fun show(
        index: Int,
        smooth: Boolean = true,
    ) {
        resting = index.coerceIn(0, maxOf(count - 1, 0))
        val x = mirrored(resting) * width
        if (smooth) smoothScrollTo(x, 0) else scrollTo(x, 0)
    }

    private fun mirrored(index: Int) = if (layoutDirection == LAYOUT_DIRECTION_RTL) count - 1 - index else index

    override fun onMeasure(
        widthSpec: Int,
        heightSpec: Int,
    ) {
        val wide = MeasureSpec.getSize(widthSpec)
        for (index in 0 until row.childCount) row.getChildAt(index).layoutParams.width = wide
        super.onMeasure(widthSpec, heightSpec)
    }

    override fun onLayout(
        changed: Boolean,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) {
        super.onLayout(changed, left, top, right, bottom)
        // A page that changes under a dragging finger must not throw the drag back.
        if (!dragging) show(resting, smooth = false)
        onMoved()
    }

    private var dragging = false

    override fun fling(velocityX: Int) {
        flung = true
        val slot = scrollX / width + if (velocityX > 0) 1 else 0
        show(mirrored(slot.coerceIn(0, maxOf(count - 1, 0))))
    }

    // A child takes the finger first, so a new touch is noticed here and not in onTouchEvent.
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            flung = false
            downX = event.x
            held = isHeld(event)
        } else if (event.actionMasked == MotionEvent.ACTION_MOVE) {
            if (held) return false
            // With no page that way, the drag is left to what is under the finger.
            val across = event.x - downX
            if (current == passEdge && across != 0f && !canScrollHorizontally(if (across > 0) -1 else 1)) return false
        }
        return super.onInterceptTouchEvent(event)
    }

    /** A screen reader turns whole pages, and the page it lands on is the one that stays. */
    override fun performAccessibilityAction(
        action: Int,
        arguments: Bundle?,
    ): Boolean {
        val step =
            when (action) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> 1
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -1
                else -> return super.performAccessibilityAction(action, arguments)
            }
        show(current + step)
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val handled = super.onTouchEvent(event)
        val lifted =
            event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL
        dragging = !lifted
        if (lifted && !flung) show(current)
        return handled
    }

    companion object {
        /** The news lie before the home page, and the owner's own pages after it. */
        const val NEWS = 0
        const val HOME = 1
        const val APPS = 2
        const val OWN = 3
    }
}
