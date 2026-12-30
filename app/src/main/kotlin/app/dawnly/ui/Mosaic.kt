package app.dawnly.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import kotlin.math.min

/**
 * The icons of a group, as large as its box lets them be, under [head] pixels left for its name.
 * Where they would get smaller than [least], the last ones are left out.
 */
class Mosaic(
    private val icons: List<Drawable>,
    private val head: Int,
    private val side: Int,
    private val gap: Int,
    private val least: Int,
    private val most: Int,
) : Drawable() {
    override fun draw(canvas: Canvas) {
        val wide = bounds.width() - 2 * side
        val high = bounds.height() - head - side
        var shown = icons.size
        var fit = best(shown, wide, high)
        while (shown > 1 && fit.second < least) fit = best(--shown, wide, high)
        val (across, size) = fit
        if (size <= 0) return
        val down = (shown + across - 1) / across
        // Spread over the box, not huddled in its middle.
        val cellWide = wide / across
        val cellHigh = high / down
        icons.take(shown).forEachIndexed { place, icon ->
            val left = bounds.left + side + place % across * cellWide + (cellWide - size) / 2
            val top = bounds.top + head + place / across * cellHigh + (cellHigh - size) / 2
            icon.setBounds(left, top, left + size, top + size)
            icon.draw(canvas)
        }
    }

    /** How many to a row makes [count] icons largest, and how large that is. */
    private fun best(
        count: Int,
        wide: Int,
        high: Int,
    ) = (1..count.coerceAtLeast(1))
        .map { across ->
            val down = (count + across - 1) / across
            across to min(min((wide - (across - 1) * gap) / across, (high - (down - 1) * gap) / down), most)
        }.maxBy { it.second }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
