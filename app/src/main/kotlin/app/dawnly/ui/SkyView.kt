package app.dawnly.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import app.dawnly.R
import app.dawnly.core.Sky
import java.util.Calendar
import kotlin.math.sin
import kotlin.random.Random

/**
 * The weather behind the home screen. [CinematicSky] draws it; before Android 13 a plainer one stands in.
 * It holds still when the phone saves power or animations are switched off.
 */
@SuppressLint("ViewConstructor")
class SkyView(
    context: Context,
) : View(context) {
    var sky: Sky? = null
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val cinematic = if (Build.VERSION.SDK_INT >= 33) CinematicSky() else null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density

    // The same drops and flakes each time, so that nothing jumps when a screen returns.
    private val seeds = Random(1).let { random -> FloatArray(DROPS * 3) { random.nextFloat() } }

    private var seconds = 0f
    private var waiting = false
    private val next =
        Runnable {
            waiting = false
            invalidate()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    // Nothing here overlaps in a way that matters, so fading it needs no second pass.
    override fun hasOverlappingRendering() = false

    override fun onDraw(canvas: Canvas) {
        val now = sky ?: return
        val moving =
            ValueAnimator.areAnimatorsEnabled() &&
                !context.getSystemService(PowerManager::class.java).isPowerSaveMode &&
                hasWindowFocus()
        // Held still, the sky keeps the moment it had, so nothing jumps when a sheet opens.
        if (moving) seconds = (SystemClock.uptimeMillis() % HOUR_MILLIS) / 1000f
        if (Build.VERSION.SDK_INT >= 33) {
            cinematic?.draw(canvas, now, !isDaytime(), seconds, width, height)
            // Drops and flakes are drawn at full size, or they blur away.
            if (now == Sky.RAIN) rain(canvas, seconds, DROPS)
            if (now == Sky.STORM) rain(canvas, seconds, DROPS * 2)
            if (now == Sky.SNOW) snow(canvas, seconds)
        } else {
            plain(canvas, now, seconds)
        }
        if (moving && !waiting) {
            waiting = true
            postOnAnimationDelayed(next, FRAME_MILLIS)
        }
    }

    private fun plain(
        canvas: Canvas,
        now: Sky,
        seconds: Float,
    ) {
        when (now) {
            Sky.CLEAR -> {
                if (isDaytime()) sun(canvas, seconds) else stars(canvas, seconds)
            }

            Sky.CLOUDY -> {
                clouds(canvas, seconds)
            }

            Sky.FOG -> {
                fog(canvas, seconds)
            }

            Sky.RAIN -> {
                rain(canvas, seconds, DROPS / 2)
            }

            Sky.SNOW -> {
                snow(canvas, seconds)
            }

            Sky.STORM -> {
                clouds(canvas, seconds)
                rain(canvas, seconds, DROPS)
            }
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) invalidate()
    }

    private fun isDaytime() = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) in DAY

    private fun glow(
        canvas: Canvas,
        x: Float,
        y: Float,
        radius: Float,
        color: Int,
    ) {
        paint.shader = RadialGradient(x, y, radius, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, radius, paint)
        paint.shader = null
    }

    private fun sun(
        canvas: Canvas,
        seconds: Float,
    ) {
        val breath = 1 + sin(seconds / 3) / 20
        glow(canvas, width * 0.86f, height * 0.08f, width * 0.55f * breath, SUN_HALO)
        glow(canvas, width * 0.86f, height * 0.08f, width * 0.16f, SUN_HEART)
    }

    private fun stars(
        canvas: Canvas,
        seconds: Float,
    ) {
        paint.color = INK
        for (star in 0 until STARS) {
            val twinkle = (sin(seconds + seeds[star * 3 + 2] * TURN) + 1) / 2
            paint.alpha = (50 + 130 * twinkle).toInt()
            val x = seeds[star * 3] * width
            val y = seeds[star * 3 + 1] * height * 0.45f
            canvas.drawCircle(x, y, density * (0.6f + seeds[star * 3 + 2]), paint)
        }
    }

    private fun clouds(
        canvas: Canvas,
        seconds: Float,
    ) {
        val color = CLOUD
        for (cloud in 0 until CLOUDS) {
            val span = width * 1.8f
            val x = (seeds[cloud * 3] * span + seconds * density * (4 + cloud * 2)) % span - width * 0.4f
            val y = height * (0.04f + 0.09f * cloud)
            val radius = width * (0.28f + 0.1f * seeds[cloud * 3 + 1])
            glow(canvas, x, y, radius, color)
            glow(canvas, x + radius * 0.6f, y + radius * 0.15f, radius * 0.8f, color)
        }
    }

    private fun fog(
        canvas: Canvas,
        seconds: Float,
    ) {
        val color = CLOUD
        for (band in 0 until CLOUDS) {
            val y = height * (0.2f + 0.16f * band)
            val x = width * (0.5f + 0.35f * sin(seconds / 9 + band * 2))
            canvas.save()
            canvas.scale(1f, FLAT, x, y)
            glow(canvas, x, y, width * 0.8f, color)
            canvas.restore()
        }
    }

    /** Near drops are longer, faster and brighter than far ones. */
    private fun rain(
        canvas: Canvas,
        seconds: Float,
        drops: Int,
    ) {
        for (drop in 0 until drops) {
            val near = seeds[drop % DROPS * 3 + 2]
            val long = (10 + 22 * near) * density
            val speed = density * (480 + 520 * near)
            val y =
                (seeds[drop % DROPS * 3 + 1] * height + drop / DROPS * long * 7 + seconds * speed) % (height + long) -
                    long
            val x = (seeds[drop % DROPS * 3] + drop / DROPS * 0.37f) % 1f * width * 1.2f - y * SLANT
            paint.color = if (drop % 3 == 0) SLATE else Color.WHITE
            paint.alpha = (70 + 150 * near).toInt()
            paint.strokeWidth = density * (0.8f + 1.2f * near)
            canvas.drawLine(x, y, x - long * SLANT, y + long, paint)
        }
    }

    private fun snow(
        canvas: Canvas,
        seconds: Float,
    ) {
        for (flake in 0 until DROPS) {
            val near = seeds[flake * 3 + 2]
            val y = (seeds[flake * 3 + 1] * height + seconds * density * (22 + 60 * near)) % height
            val x = seeds[flake * 3] * width + sin(seconds * 0.8f + near * TURN) * 16 * density
            val radius = density * (1.6f + 3.4f * near * near)
            // A faint cool rim, so that a white flake shows on a pale ground too.
            paint.color = SLATE
            paint.alpha = FLAKE_RIM
            canvas.drawCircle(x, y, radius + density, paint)
            paint.color = Color.WHITE
            paint.alpha = (170 + 85 * near).toInt()
            canvas.drawCircle(x, y, radius, paint)
        }
    }

    private companion object {
        const val DROPS = 110
        const val STARS = 40
        const val CLOUDS = 4
        const val FRAME_MILLIS = 22L
        const val HOUR_MILLIS = 3_600_000L
        const val TURN = 6.28f
        const val SLANT = 0.18f
        const val FLAT = 0.28f
        const val FLAKE_RIM = 45
        const val SLATE = 0xFF5B6B9A.toInt()
        const val SUN_HALO = 0x59FFC46B
        const val SUN_HEART = 0x8CFFF0C2.toInt()
        const val CLOUD = 0x80FFFFFF.toInt()
        const val INK = 0xFF24161A.toInt()
        val DAY = 6..18
    }
}

/** The sky in a word. */
val Sky.label
    get() =
        when (this) {
            Sky.CLEAR -> R.string.sky_clear
            Sky.CLOUDY -> R.string.sky_cloudy
            Sky.FOG -> R.string.sky_fog
            Sky.RAIN -> R.string.sky_rain
            Sky.SNOW -> R.string.sky_snow
            Sky.STORM -> R.string.sky_storm
        }
