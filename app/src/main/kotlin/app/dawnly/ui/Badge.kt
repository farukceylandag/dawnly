package app.dawnly.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable

/** A round mark with a number in it, ringed so that it stands off any icon. */
class Badge(
    private val words: String,
    private val fill: Int,
    private val ring: Int,
    font: Typeface,
) : Drawable() {
    private val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            textAlign = Paint.Align.CENTER
        }

    override fun draw(canvas: Canvas) {
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        val radius = bounds.width() / 2f
        paint.color = ring
        canvas.drawCircle(x, y, radius, paint)
        paint.color = fill
        canvas.drawCircle(x, y, radius * INSIDE, paint)
        paint.color = ring
        paint.textSize = radius * if (words.length > 2) SMALL else LARGE
        canvas.drawText(words, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(filter: ColorFilter?) {
        paint.colorFilter = filter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    private companion object {
        const val INSIDE = 0.84f
        const val LARGE = 1.05f
        const val SMALL = 0.8f
    }
}
