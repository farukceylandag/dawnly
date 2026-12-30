package app.dawnly.ui.panel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import app.dawnly.R
import app.dawnly.ui.Style
import kotlin.math.abs

/** The whole screen while the user speaks: the words as they come, the voice, and who gets them. */
@SuppressLint("ViewConstructor") // built in code only, never from a layout
class ListeningView(
    private val style: Style,
    context: Context,
    who: View,
    onStop: () -> Unit,
) : LinearLayout(context) {
    private val words =
        style.text("", Style.Text.DISPLAY).apply {
            textSize = WORDS_SP
            typeface = Typeface.create(Typeface.SANS_SERIF, LIGHT, false)
            maxLines = WORD_LINES
        }
    private val wave = Wave(context)

    init {
        orientation = VERTICAL
        background = style.backdrop(opaque = true)
        isClickable = true
        setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars())
            val side = style.dp(SIDE_DP)
            view.setPadding(side, bars.top + style.dp(40), side, bars.bottom + side)
            insets
        }
        addView(style.caption(context.getString(R.string.listening)))
        addView(words, style.below(14))
        addView(wave, LayoutParams(Style.MATCH, 0, 1f))
        addView(pane(who, onStop))
    }

    private fun pane(
        who: View,
        onStop: () -> Unit,
    ) = style.column().apply {
        background = style.glass(PANE_RADIUS)
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(style.dp(12), style.dp(12), style.dp(12), style.dp(14))
        addView(style.caption(context.getString(R.string.who_to_ask)), style.below(0))
        addView(who, style.below(8))
        val mic =
            style.iconButton(R.drawable.ic_mic, context.getString(R.string.stop), style.accent, style.onAccent)
        mic.background = style.rounded(style.accent, MIC_DP / 2)
        mic.setOnClickListener { onStop() }
        addView(mic, LayoutParams(style.dp(MIC_DP), style.dp(MIC_DP)).apply { topMargin = style.dp(12) })
        val note = style.text(context.getString(R.string.voice_note), Style.Text.CAPTION, tint = style.muted)
        note.textAlignment = TEXT_ALIGNMENT_CENTER
        addView(note, style.below(8))
    }

    fun show(heard: String) {
        words.text = heard
    }

    /** [rms] is the recogniser's loudness, about -2 to 10. */
    fun level(rms: Float) = wave.level(((rms + 2f) / 12f).coerceIn(0f, 1f))

    private inner class Wave(
        context: Context,
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = this@ListeningView.style.accent }
        private var loudness = 0f

        fun level(value: Float) {
            loudness = value
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val bar = style.dp(BAR_DP).toFloat()
            val step = bar + style.dp(BAR_GAP_DP)
            var x = (width - step * BARS + style.dp(BAR_GAP_DP)) / 2
            for (index in 0 until BARS) {
                // Tallest in the middle, with every other bar a little shorter.
                val shape = 1f - abs(index - BARS / 2) / (BARS / 2 + 1f)
                val ripple = if (index % 2 == 0) 1f else RIPPLE
                val half = (bar + style.dp(WAVE_DP) * loudness * shape * ripple) / 2
                canvas.drawRoundRect(x, height / 2 - half, x + bar, height / 2 + half, bar / 2, bar / 2, paint)
                x += step
            }
        }
    }

    private companion object {
        const val WORDS_SP = 30f
        const val LIGHT = 300
        const val WORD_LINES = 6
        const val SIDE_DP = 16
        const val PANE_RADIUS = 36
        const val MIC_DP = 88
        const val BARS = 17
        const val BAR_DP = 8
        const val BAR_GAP_DP = 6
        const val WAVE_DP = 90
        const val RIPPLE = 0.7f
    }
}
