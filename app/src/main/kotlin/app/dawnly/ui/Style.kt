package app.dawnly.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.dawnly.R
import kotlin.math.roundToInt

/** The one place for colours, type, shapes and controls. Screens do not style views themselves. */
class Style(
    private val context: Context,
) {
    private val night =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

    val ink = color(R.color.ink)
    val muted = color(R.color.muted)
    val surface = color(R.color.surface)
    val accent = color(R.color.accent)
    val onAccent = color(R.color.on_accent)
    val primary = ink
    val onPrimary = if (night) color(R.color.on_accent) else color(R.color.paper)

    private val regular = context.resources.getFont(R.font.geist_regular)
    private val medium = context.resources.getFont(R.font.geist_medium)
    private val semiBold = context.resources.getFont(R.font.geist_semibold)

    enum class Text(
        val size: Float,
    ) {
        DISPLAY(28f),
        TITLE(20f),
        BODY(15f),
        SMALL(13f),
        CAPTION(11f),
    }

    enum class Weight { REGULAR, MEDIUM, STRONG }

    fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

    fun rounded(
        fill: Int,
        radius: Int,
    ) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
    }

    /** The warm glow behind every screen. */
    fun glow(radius: Int = 0) =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(color(R.color.glow_start), color(R.color.glow_middle), color(R.color.glow_end)),
        ).apply { cornerRadius = dp(radius).toFloat() }

    fun text(
        value: CharSequence,
        size: Text,
        weight: Weight = Weight.REGULAR,
        tint: Int = ink,
        maxLines: Int = Int.MAX_VALUE,
    ) = TextView(context).apply {
        text = value
        textSize = size.size
        typeface =
            when (weight) {
                Weight.REGULAR -> regular
                Weight.MEDIUM -> medium
                Weight.STRONG -> semiBold
            }
        setTextColor(tint)
        this.maxLines = maxLines
        if (maxLines != Int.MAX_VALUE) ellipsize = TextUtils.TruncateAt.END
    }

    fun label(value: CharSequence) = text(value, Text.SMALL, Weight.STRONG, muted)

    fun icon(
        drawable: Int,
        tint: Int,
        size: Int,
    ) = checkNotNull(context.getDrawable(drawable)).mutate().apply {
        setTint(tint)
        setBounds(0, 0, dp(size), dp(size))
    }

    /** A button with an icon and, unless the text is empty, a word. */
    fun chip(
        value: CharSequence,
        drawable: Int,
        selected: Boolean = false,
        onClick: (View) -> Unit,
    ): TextView {
        val tint = if (selected) onAccent else ink
        return text(value, Text.SMALL, if (selected) Weight.STRONG else Weight.MEDIUM, tint).apply {
            setCompoundDrawablesRelative(icon(drawable, tint, 17), null, null, null)
            compoundDrawablePadding = if (value.isEmpty()) 0 else dp(7)
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(44)
            setPaddingRelative(dp(13), dp(8), dp(14), dp(8))
            background = rounded(if (selected) accent else surface, 16)
            setOnClickListener(onClick)
        }
    }

    /** A round icon-only button. [description] is what a screen reader says. */
    fun iconButton(
        drawable: Int,
        description: CharSequence,
        fill: Int = surface,
        tint: Int = ink,
    ) = ImageView(context).apply {
        setImageDrawable(icon(drawable, tint, 24))
        scaleType = ImageView.ScaleType.CENTER
        background = rounded(fill, 28)
        contentDescription = description
        minimumWidth = dp(56)
        minimumHeight = dp(56)
    }

    fun row() = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }

    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    /** Full width, with a gap above. */
    fun below(gap: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(gap) }

    /** Own size, with a gap before. */
    fun after(gap: Int) = LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(gap) }

    /** Takes the width that is left. */
    fun filling(
        height: Int = WRAP,
        gap: Int = 0,
    ) = LinearLayout.LayoutParams(0, height, 1f).apply { marginStart = dp(gap) }

    private fun color(resource: Int) = context.getColor(resource)

    companion object {
        const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
