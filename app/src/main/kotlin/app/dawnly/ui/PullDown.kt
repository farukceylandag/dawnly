package app.dawnly.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * A screen or a pop-up that can be pulled down and away: once nothing under the finger can scroll
 * further up, dragging down carries [content] with it, and past a way it is [gone].
 */
@SuppressLint("ViewConstructor")
class PullDown(
    context: Context,
    private val content: View,
    private val gone: () -> Unit,
) : FrameLayout(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val far = FAR_DP * resources.displayMetrics.density
    private var startX = 0f
    private var startY = 0f
    private var atTop = false

    init {
        addView(content)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.rawX
                startY = event.rawY
                atTop = !scrollsUp(content, event.x, event.y)
            }

            MotionEvent.ACTION_MOVE -> {
                val down = event.rawY - startY
                return atTop && down > slop && down > 2 * abs(event.rawX - startX)
            }
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val down = maxOf(event.rawY - startY, 0f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.rawX
                startY = event.rawY
                atTop = true
            }

            MotionEvent.ACTION_MOVE -> {
                content.translationY = down
            }

            MotionEvent.ACTION_UP -> {
                if (down > far) leave() else settle()
            }

            MotionEvent.ACTION_CANCEL -> {
                settle()
            }
        }
        return true
    }

    private fun settle() {
        content.animate().translationY(0f).start()
    }

    private fun leave() {
        content
            .animate()
            .translationY(height.toFloat())
            .setDuration(LEAVE_MILLIS)
            .withEndAction(gone)
            .start()
    }

    /** Whether anything under this point still has something above to show. */
    private fun scrollsUp(
        view: View,
        x: Float,
        y: Float,
    ): Boolean {
        if (view.canScrollVertically(-1)) return true
        if (view !is ViewGroup) return false
        val insideX = x - view.left + view.scrollX
        val insideY = y - view.top + view.scrollY
        return (0 until view.childCount).map(view::getChildAt).any { child ->
            child.visibility == VISIBLE &&
                insideX >= child.left &&
                insideX < child.right &&
                insideY >= child.top &&
                insideY < child.bottom &&
                scrollsUp(child, insideX, insideY)
        }
    }

    private companion object {
        const val FAR_DP = 120
        const val LEAVE_MILLIS = 180L
    }
}

/** A screen's content, which pulling down from its top closes. */
fun Activity.setPullableContent(content: View) =
    setContentView(
        PullDown(this, content) {
            finish()
            @Suppress("DEPRECATION") // its replacement only exists from API 34
            overridePendingTransition(0, 0)
        },
    )
