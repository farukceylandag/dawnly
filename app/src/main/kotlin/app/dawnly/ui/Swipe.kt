package app.dawnly.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs

/** What [swipeAway] marks its cards with, so that the pages do not turn under a drag that starts on one. */
const val SWIPEABLE = "swipeable"

/** A card is under the finger or on its way somewhere: a rebuild now would take it away. */
fun ViewGroup.moving() =
    (0 until childCount).map(::getChildAt).any {
        it.translationY != 0f || (it.translationX != 0f && it.alpha > 0f)
    }

/**
 * A card dragged aside goes. With [bothWays] off only a drag toward the start side takes it, and the
 * other way is left to whatever is behind.
 */
@SuppressLint("ClickableViewAccessibility")
fun View.swipeAway(
    bothWays: Boolean,
    onGone: () -> Unit,
) {
    tag = SWIPEABLE
    val slop = ViewConfiguration.get(context).scaledTouchSlop
    var startX = 0f
    var startY = 0f
    var dragging = false

    fun allowed(across: Float) = bothWays || across * (if (layoutDirection == View.LAYOUT_DIRECTION_RTL) -1 else 1) > 0

    setOnTouchListener { view, event ->
        val across = event.rawX - startX
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.rawX
                startY = event.rawY
                dragging = false
            }

            MotionEvent.ACTION_MOVE -> {
                if (!dragging && allowed(across) && abs(across) > slop && abs(across) > abs(event.rawY - startY)) {
                    dragging = true
                    view.isPressed = false
                    view.parent.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging) {
                    view.translationX = if (allowed(across)) across else 0f
                    view.alpha = 1f - abs(view.translationX) / view.width
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val far = event.actionMasked == MotionEvent.ACTION_UP && allowed(across) && abs(across) > view.width / 3
                if (dragging && far) {
                    val off = if (across > 0) view.width.toFloat() else -view.width.toFloat()
                    view
                        .settle()
                        .translationX(off)
                        .alpha(0f)
                        .withEndAction(onGone)
                        .start()
                } else if (dragging) {
                    view
                        .settle()
                        .translationX(0f)
                        .alpha(1f)
                        .start()
                }
            }
        }
        dragging
    }
    accessibilityDelegate =
        object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: AccessibilityNodeInfo,
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_DISMISS)
            }

            override fun performAccessibilityAction(
                host: View,
                action: Int,
                args: Bundle?,
            ): Boolean {
                if (action != AccessibilityNodeInfo.ACTION_DISMISS) {
                    return super.performAccessibilityAction(host, action, args)
                }
                onGone()
                return true
            }
        }
}

/** The view's one animator keeps what a refill last asked of it, so a swipe says its own timing. */
private fun View.settle() =
    animate()
        .setStartDelay(0)
        .setDuration(SETTLE_MILLIS)
        .setInterpolator(DecelerateInterpolator())

private const val SETTLE_MILLIS = 200L
