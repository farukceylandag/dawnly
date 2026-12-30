package app.dawnly.ui.home

import android.annotation.SuppressLint
import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.FrameLayout

/** Around another app's widget, which keeps its taps; holding it anywhere is ours. */
@SuppressLint("ViewConstructor")
class WidgetFrame(
    context: Context,
    onHeld: (WidgetFrame) -> Unit,
) : FrameLayout(context) {
    private var held = false
    private val presses =
        GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(event: MotionEvent) = true

                override fun onLongPress(event: MotionEvent) {
                    held = true
                    onHeld(this@WidgetFrame)
                }
            },
        )

    init {
        // What a screen reader or a switch uses to hold it.
        setOnLongClickListener {
            onHeld(this)
            true
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) held = false
        presses.onTouchEvent(event)
        return held
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        presses.onTouchEvent(event)
        return true
    }
}
