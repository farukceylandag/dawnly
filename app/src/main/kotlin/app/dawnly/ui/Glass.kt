package app.dawnly.ui

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RuntimeShader
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import app.dawnly.R
import app.dawnly.data.UserStore

/**
 * The sky behind every screen, in the chosen tone, and the glass laid on it.
 *
 * The sky is a function of the screen position, so glass needs no bitmap and no blur pass: it draws the
 * same sky softer, bends it towards the middle near its edges, lifts the colours and adds a lit rim.
 */
@SuppressLint("UseRequiresApi") // the annotation it asks for is in a library we do not carry
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class Glass(
    private val context: Context,
    private val radius: Float,
    private val kind: Kind,
) : Drawable() {
    enum class Kind { SKY, PANE, SHEET }

    private val shader = RuntimeShader(SOURCE)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val at = IntArray(2)

    init {
        val tone = UserStore(context).tone
        colour("top", tone.top)
        colour("mid", tone.middle)
        colour("low", tone.low)
        colour("bottom", tone.bottom)
        colour("one", tone.one)
        colour("two", tone.two)
        colour("three", tone.three)
        colour("tint", if (kind == Kind.SHEET) tone.sheet else R.color.glass_tint)
        val metrics = context.resources.displayMetrics
        shader.setFloatUniform("screen", metrics.widthPixels.toFloat(), metrics.heightPixels.toFloat())
        shader.setFloatUniform("bevel", BEVEL_DP * metrics.density)
        shader.setFloatUniform("kind", kind.ordinal.toFloat())
        paint.shader = shader
    }

    private fun colour(
        name: String,
        resource: Int,
    ) = shader.setColorUniform(name, context.getColor(resource))

    override fun draw(canvas: Canvas) {
        (callback as? View)?.getLocationOnScreen(at)
        shader.setFloatUniform("origin", at[0].toFloat(), at[1].toFloat())
        shader.setFloatUniform("size", bounds.width().toFloat(), bounds.height().toFloat())
        shader.setFloatUniform("radius", minOf(radius, bounds.width() / 2f, bounds.height() / 2f))
        canvas.drawRect(bounds, paint)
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
        const val BEVEL_DP = 18f
        val SOURCE =
            """
            uniform float2 screen;
            uniform float2 origin;
            uniform float2 size;
            uniform float radius;
            uniform float bevel;
            uniform float kind;
            layout(color) uniform half4 top;
            layout(color) uniform half4 mid;
            layout(color) uniform half4 low;
            layout(color) uniform half4 bottom;
            layout(color) uniform half4 one;
            layout(color) uniform half4 two;
            layout(color) uniform half4 three;
            layout(color) uniform half4 tint;

            half3 blob(half3 under, float2 p, float2 centre, float r, half4 colour, float soft) {
                float spread = max(soft, r * screen.x * 0.75);
                float a = 1.0 - smoothstep(-spread, spread, distance(p, centre * screen) - r * screen.x);
                return mix(under, colour.rgb, half(a) * colour.a);
            }

            half3 sky(float2 p, float soft) {
                float2 u = p / screen;
                float t = clamp(u.y + (u.x - 0.5) * 0.2, 0.0, 1.0);
                half3 c = mix(top.rgb, mid.rgb, half(smoothstep(0.02, 0.4, t)));
                c = mix(c, low.rgb, half(smoothstep(0.38, 0.7, t)));
                c = mix(c, bottom.rgb, half(smoothstep(0.68, 0.98, t)));
                c = blob(c, p, float2(0.05, 0.03), 0.55, one, soft);
                c = blob(c, p, float2(1.06, 0.10), 0.40, two, soft);
                return blob(c, p, float2(0.45, 1.02), 0.58, three, soft);
            }

            /* Distance to the edge of the rounded rectangle, negative inside. */
            float edge(float2 p) {
                float2 q = abs(p - size * 0.5) - (size * 0.5 - radius);
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
            }

            half4 main(float2 xy) {
                float d = edge(xy);
                half mask = half(clamp(0.5 - d, 0.0, 1.0));
                if (kind < 0.5) return half4(sky(xy + origin, screen.x * 0.09) * mask, mask);

                float2 n = normalize(float2(edge(xy + float2(1.0, 0.0)) - edge(xy - float2(1.0, 0.0)),
                                            edge(xy + float2(0.0, 1.0)) - edge(xy - float2(0.0, 1.0))) + 0.0001);
                float rim = clamp(1.0 + d / min(bevel, radius + 1.0), 0.0, 1.0);
                float2 p = xy + origin - n * rim * rim * bevel * 2.2;
                half3 c = sky(p, screen.x * 0.24);
                half grey = dot(c, half3(0.21, 0.72, 0.07));
                c = mix(half3(grey), c, 1.35);
                c = mix(c, tint.rgb, tint.a);

                float light = dot(n, normalize(float2(-0.35, -1.0)));
                float line = smoothstep(-3.0, -0.5, d);
                c += half(line * (0.25 + 0.65 * max(light, 0.0) + 0.35 * max(-light, 0.0)));
                // A sheen across the top, and a thin shade inside the lower edge: thickness.
                c += half(0.10 * (1.0 - smoothstep(0.0, 0.55, xy.y / size.y)));
                c -= half(0.07 * rim * max(-light, 0.0) * (1.0 - line));
                c += half(rim * rim * 0.09);
                return half4(clamp(c, 0.0, 1.0) * mask, mask);
            }
            """.trimIndent()
    }
}
