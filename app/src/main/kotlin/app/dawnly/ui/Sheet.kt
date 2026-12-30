package app.dawnly.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Insets
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import app.dawnly.R
import app.dawnly.data.UserStore

/** The card at the bottom of the screen that the panel and every pop-up are drawn on. */
fun Style.sheetBody(): LinearLayout =
    column().apply {
        setPadding(dp(20), dp(16), dp(20), dp(22))
        background = backdrop(SHEET_RADIUS)
        isClickable = true
    }

/**
 * Full screen holder that keeps [body] at the bottom, above the keyboard, or with [full] over the whole
 * screen. A tap outside closes it.
 */
fun Style.sheetHolder(
    body: View,
    onOutside: () -> Unit,
    full: Boolean = false,
): View {
    val scroll =
        ScrollView(body.context).apply {
            clipToOutline = true
            isFillViewport = full
            addView(body)
        }
    val holder = FrameLayout(body.context)
    holder.apply {
        setOnClickListener { onOutside() }
        // Back closes it too; a reader need not stop on an unnamed area.
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        val high = if (full) Style.MATCH else Style.WRAP
        addView(scroll, FrameLayout.LayoutParams(Style.MATCH, high, Gravity.BOTTOM))
        setOnApplyWindowInsetsListener { view, insets ->
            val bars: Insets = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            view.setPadding(dp(8), bars.top + dp(8), dp(8), bars.bottom + dp(8))
            insets
        }
    }
    return PullDown(body.context, holder, onOutside)
}

/**
 * A pop-up in the app's own look. [content] fills it and gets the way to close it. One opened [from]
 * a box grows out of it until it covers the screen.
 */
fun Activity.showSheet(
    style: Style,
    title: CharSequence,
    onClosed: () -> Unit = {},
    from: View? = null,
    content: (body: LinearLayout, close: () -> Unit) -> Unit,
) {
    val dialog = Dialog(this, R.style.Theme_Dawnly_Modal)
    val body = style.sheetBody()
    val heading = style.text(title, Style.Text.TITLE, Style.Weight.STRONG)
    heading.setPaddingRelative(style.dp(6), style.dp(6), style.dp(6), 0)
    body.addView(heading)
    content(body, dialog::dismiss)
    dialog.setTitle(title)
    dialog.setContentView(style.sheetHolder(body, dialog::dismiss, full = from != null))
    dialog.window?.setLayout(Style.MATCH, Style.MATCH)
    // Over a picture the sheet has no tone of its own: the blur behind it is what makes it glass.
    dialog.window?.takeIf { UserStore(this).background != Background.SUNRISE }?.let { window ->
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.attributes = window.attributes.apply { blurBehindRadius = style.dp(SHEET_BLUR_DP) }
    }
    dialog.show()
    from?.let { grow(body, it) }
    val leaving =
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit

            override fun onViewDetachedFromWindow(view: View) = dialog.dismiss()
        }
    window.decorView.addOnAttachStateChangeListener(leaving)
    dialog.setOnDismissListener {
        window.decorView.removeOnAttachStateChangeListener(leaving)
        onClosed()
    }
}

/** [card] starts where [box] is, at its size, and spreads to its own. */
private fun grow(
    card: View,
    box: View,
) {
    card.alpha = 0f
    card.viewTreeObserver.addOnPreDrawListener(
        object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                card.viewTreeObserver.removeOnPreDrawListener(this)
                val start = IntArray(2).also(box::getLocationOnScreen)
                val end = IntArray(2).also(card::getLocationOnScreen)
                card.pivotX = 0f
                card.pivotY = 0f
                card.scaleX = box.width / card.width.toFloat()
                card.scaleY = box.height / card.height.toFloat()
                card.translationX = (start[0] - end[0]).toFloat()
                card.translationY = (start[1] - end[1]).toFloat()
                card
                    .animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationX(0f)
                    .translationY(0f)
                    .setInterpolator(DecelerateInterpolator())
                    .setDuration(GROW_MILLIS)
                    .start()
                return true
            }
        },
    )
}

private const val GROW_MILLIS = 320L
private const val SHEET_RADIUS = 36
private const val SHEET_BLUR_DP = 24
