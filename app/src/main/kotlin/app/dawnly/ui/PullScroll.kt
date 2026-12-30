package app.dawnly.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.ScrollView
import kotlin.math.abs
import kotlin.math.min

/**
 * A list that asks again when pulled down from its top. [page] is what follows the finger, the list's
 * own content unless more of the screen belongs to it.
 */
@SuppressLint("ViewConstructor")
class PullScroll(
    context: Context,
    private val page: View? = null,
    private val onPull: () -> Unit,
) : ScrollView(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val far = FAR_DP * resources.displayMetrics.density
    private var startX = 0f
    private var startY = 0f
    private var pulling = false
    private var pulled = 0f

    private val moving get() = page ?: getChildAt(0)

    // Measured on the screen, not in the list: the list itself moves along with the page.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.rawX
                startY = event.rawY
                pulling = false
            }

            MotionEvent.ACTION_MOVE -> {
                val down = event.rawY - startY
                if (!pulling && !canScrollVertically(-1) && down > slop && down > abs(event.rawX - startX)) {
                    pulling = true
                    startY = event.rawY
                    // What was under the finger lets go of it.
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    parent.requestDisallowInterceptTouchEvent(true)
                }
                if (pulling) {
                    // The further, the heavier.
                    val wanted = (event.rawY - startY).coerceAtLeast(0f) / 2
                    if (pulled < far && wanted >= far) performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    pulled = min(wanted, far * 2)
                    moving.translationY = pulled
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pulling) {
                    pulling = false
                    if (event.actionMasked == MotionEvent.ACTION_UP && pulled >= far) {
                        onPull()
                    } else {
                        moving
                            .animate()
                            .translationY(0f)
                            .setStartDelay(0)
                            .start()
                    }
                    pulled = 0f
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(event)
    }

    private companion object {
        const val FAR_DP = 72
    }
}
