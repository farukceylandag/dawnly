package app.dawnly.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Insets
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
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

/** Full screen holder that keeps [body] at the bottom, above the keyboard. A tap outside closes it. */
fun Style.sheetHolder(
    body: View,
    onOutside: () -> Unit,
): View {
    val scroll =
        ScrollView(body.context).apply {
            clipToOutline = true
            addView(body)
        }
    val holder = FrameLayout(body.context)
    holder.apply {
        setOnClickListener { onOutside() }
        // Back closes it too; a reader need not stop on an unnamed area.
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(scroll, FrameLayout.LayoutParams(Style.MATCH, Style.WRAP, Gravity.BOTTOM))
        setOnApplyWindowInsetsListener { view, insets ->
            val bars: Insets = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            view.setPadding(dp(8), bars.top + dp(8), dp(8), bars.bottom + dp(8))
            insets
        }
    }
    return PullDown(body.context, holder, onOutside)
}

/** A pop-up in the app's own look. [content] fills it and gets the way to close it. */
fun Activity.showSheet(
    style: Style,
    title: CharSequence,
    onClosed: () -> Unit = {},
    content: (body: LinearLayout, close: () -> Unit) -> Unit,
) {
    val dialog = Dialog(this, R.style.Theme_Dawnly_Modal)
    val body = style.sheetBody()
    val heading = style.text(title, Style.Text.TITLE, Style.Weight.STRONG)
    heading.setPaddingRelative(style.dp(6), style.dp(6), style.dp(6), 0)
    body.addView(heading)
    content(body, dialog::dismiss)
    dialog.setOnDismissListener { onClosed() }
    dialog.setTitle(title)
    dialog.setContentView(style.sheetHolder(body, dialog::dismiss))
    dialog.window?.setLayout(Style.MATCH, Style.MATCH)
    // Over a picture the sheet has no tone of its own: the blur behind it is what makes it glass.
    dialog.window?.takeIf { UserStore(this).background != Background.SUNRISE }?.let { window ->
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.attributes = window.attributes.apply { blurBehindRadius = style.dp(SHEET_BLUR_DP) }
    }
    dialog.show()
    window.decorView.addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit

            override fun onViewDetachedFromWindow(view: View) = dialog.dismiss()
        },
    )
}

private const val SHEET_RADIUS = 36
private const val SHEET_BLUR_DP = 24
