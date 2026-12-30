package app.dawnly.ui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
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
        // Follow the screen's side even when a notification is written in the other direction.
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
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
        picture: Drawable? = null,
        onClick: (View) -> Unit,
    ): TextView {
        val tint = if (selected) onAccent else ink
        return text(value, Text.SMALL, if (selected) Weight.STRONG else Weight.MEDIUM, tint).apply {
            // An app's own icon keeps its colours; ours take the text colour.
            val mark = picture?.apply { setBounds(0, 0, dp(22), dp(22)) } ?: icon(drawable, tint, 17)
            setCompoundDrawablesRelative(mark, null, null, null)
            compoundDrawablePadding = if (value.isEmpty()) 0 else dp(7)
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            setPaddingRelative(dp(13), dp(8), dp(14), dp(8))
            background = rounded(if (selected) accent else surface, 16)
            setOnClickListener(onClick)
            isSelected = selected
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

    /** A wide button. The primary one is filled, the other is just words. */
    fun button(
        value: CharSequence,
        primary: Boolean = true,
        onClick: (View) -> Unit,
    ) = text(value, Text.BODY, Weight.STRONG, if (primary) onPrimary else ink).apply {
        gravity = Gravity.CENTER
        textAlignment = View.TEXT_ALIGNMENT_GRAVITY
        if (primary) background = rounded(this@Style.primary, BUTTON_RADIUS)
        minHeight = dp(48)
        setOnClickListener(onClick)
    }

    fun field(
        hint: CharSequence,
        value: String = "",
        minLines: Int = 1,
        maxLines: Int = FIELD_LINES,
    ) = EditText(context).apply {
        setText(value)
        this.hint = hint
        setTextColor(ink)
        setHintTextColor(muted)
        typeface = regular
        textSize = Text.BODY.size
        this.minLines = minLines
        this.maxLines = maxLines
        gravity = Gravity.TOP
        inputType =
            InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            if (maxLines > 1) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        background = rounded(surface, 20)
        setPadding(dp(16), dp(12), dp(16), dp(12))
    }

    /** A frosted row that holds other views. */
    fun panelRow() =
        row().apply {
            background = rounded(surface, 20)
            minimumHeight = dp(56)
            setPaddingRelative(dp(14), dp(4), dp(6), dp(4))
        }

    /** A row the user ticks on and off. */
    fun choice(
        value: CharSequence,
        picture: Drawable?,
        selected: Boolean,
        onClick: (View) -> Unit,
    ) = text(value, Text.BODY, if (selected) Weight.STRONG else Weight.REGULAR).apply {
        picture?.setBounds(0, 0, dp(32), dp(32))
        val mark = if (selected) icon(R.drawable.ic_check, ink, 22) else null
        setCompoundDrawablesRelative(picture, null, mark, null)
        compoundDrawablePadding = dp(12)
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(56)
        setPaddingRelative(dp(12), dp(8), dp(16), dp(8))
        background = rounded(surface, 20).apply { if (selected) setStroke(dp(2), accent) }
        this.isSelected = selected
        setOnClickListener(onClick)
    }

    /** A setting that is on or off. The whole row is the target. */
    fun toggle(
        title: CharSequence,
        note: CharSequence = "",
        checked: Boolean,
        onChange: (Boolean) -> Unit,
    ) = Switch(context).apply {
        text = titled(title, note)
        isChecked = checked
        setTextColor(ink)
        typeface = regular
        textSize = Text.BODY.size
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        minHeight = dp(56)
        switchPadding = dp(12)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(states, intArrayOf(accent, ink))
        trackTintList = ColorStateList(states, intArrayOf(accent, muted))
        setPaddingRelative(dp(16), dp(8), dp(12), dp(8))
        background = rounded(surface, 20)
        setOnCheckedChangeListener { _, value -> onChange(value) }
    }

    /** A setting that opens something. */
    fun link(
        title: CharSequence,
        note: CharSequence = "",
        onClick: (View) -> Unit,
    ) = text(titled(title, note), Text.BODY).apply {
        setCompoundDrawablesRelative(null, null, icon(R.drawable.ic_next, muted, 20), null)
        compoundDrawablePadding = dp(12)
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(56)
        setPaddingRelative(dp(16), dp(8), dp(12), dp(8))
        background = rounded(surface, 20)
        setOnClickListener(onClick)
    }

    private fun titled(
        title: CharSequence,
        note: CharSequence,
    ) = SpannableStringBuilder(title).apply {
        if (note.isEmpty()) return@apply
        append("\n")
        val from = length
        append(note)
        setSpan(RelativeSizeSpan(Text.SMALL.size / Text.BODY.size), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(ForegroundColorSpan(muted), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    fun flow() = FlowLayout(context)

    fun row() = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }

    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    /** Full width, with a gap above. */
    fun below(
        gap: Int,
        height: Int = WRAP,
    ) = LinearLayout.LayoutParams(MATCH, height).apply { topMargin = dp(gap) }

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
        private const val BUTTON_RADIUS = 26
        private const val FIELD_LINES = 6
    }
}
