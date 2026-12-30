package app.dawnly.ui

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import app.dawnly.core.Sky
import org.intellij.lang.annotations.Language

/**
 * The sky in depth: drifting lit cloud, sun rays, stars, fog and far lightning.
 * It stays light enough everywhere for dark words to read over it.
 */
@SuppressLint("UseRequiresApi") // the annotation it asks for is in a library we do not carry
@TargetApi(33)
class CinematicSky {
    private val shader = RuntimeShader(SOURCE)
    private val paint = Paint().apply { shader = this@CinematicSky.shader }
    private val node =
        RenderNode("sky").apply {
            setUseCompositingLayer(true, null)
            pivotX = 0f
            pivotY = 0f
            scaleX = SHRINK.toFloat()
            scaleY = SHRINK.toFloat()
        }

    fun draw(
        canvas: Canvas,
        sky: Sky,
        night: Boolean,
        seconds: Float,
        width: Int,
        height: Int,
    ) {
        // Worked out at a quarter of the size and scaled up: sixteen times less to do, and cloud is soft anyway.
        val smallWidth = (width + SHRINK - 1) / SHRINK
        val smallHeight = (height + SHRINK - 1) / SHRINK
        node.setPosition(0, 0, smallWidth, smallHeight)
        shader.setFloatUniform("size", smallWidth.toFloat(), smallHeight.toFloat())
        shader.setFloatUniform("time", seconds % TIME_WRAP)
        shader.setFloatUniform("kind", sky.ordinal.toFloat())
        shader.setFloatUniform("night", if (night) 1f else 0f)
        node.beginRecording().drawRect(0f, 0f, smallWidth.toFloat(), smallHeight.toFloat(), paint)
        node.endRecording()
        canvas.drawRenderNode(node)
    }

    private companion object {
        const val SHRINK = 4
        const val TIME_WRAP = 600f

        // kind follows the order of Sky: clear, cloudy, fog, rain, snow, storm.
        @Language("AGSL")
        val SOURCE =
            """
            uniform float2 size;
            uniform float time;
            uniform float kind;
            uniform float night;

            float m289(float x) {
                float r = x - 289.0 * floor(x * (1.0 / 289.0));
                return r - 289.0 * step(288.5, r);
            }

            float hash(float2 p) {
                // Whole numbers all the way: two cells must agree on the corner they share to the last bit,
                // or a line shows between them. It also has no sine, which loses its precision far out.
                float a = m289(p.x);
                a = m289((34.0 * a + 10.0) * a);
                a = m289(a + p.y);
                a = m289((34.0 * a + 10.0) * a);
                return (a + 0.5) / 289.0;
            }

            float noise(float2 p) {
                float2 i = floor(p);
                float2 f = fract(p);
                float2 u = f * f * (3.0 - 2.0 * f);
                return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), u.x),
                           mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), u.x), u.y);
            }

            float fbm(float2 p) {
                float sum = 0.0;
                float half_ = 0.5;
                for (int i = 0; i < 4; i++) {
                    sum += half_ * noise(p);
                    p = p * 2.03 + float2(17.0, 9.0);
                    half_ *= 0.5;
                }
                return sum / 0.9375;
            }

            /* Paint a colour over what is there, both already multiplied by their alpha. */
            float4 over(float4 under, float3 colour, float a) {
                a = clamp(a, 0.0, 1.0);
                return float4(colour * a, a) + under * (1.0 - a);
            }

            float4 clouds(float4 c, float2 uv, float cover, float3 lit, float3 shade, float speed, float scale, float strength) {
                float2 p = float2(uv.x * scale + time * speed, uv.y * scale * 1.7);
                float warp = fbm(p * 0.7 + float2(time * speed * 0.4, 3.0));
                float body = fbm(p + warp);
                float a = smoothstep(1.0 - cover, 1.0 - cover + 0.3, body);
                // Brighter where the cloud thins toward the light above.
                float top = clamp((body - fbm(p + warp + float2(0.0, -0.18))) * 4.0 + 0.5, 0.0, 1.0);
                float height_ = 1.0 - smoothstep(0.7, 1.7, uv.y);
                return over(c, mix(shade, lit, top), a * height_ * strength);
            }

            float4 main(float2 xy) {
                float2 uv = xy / size.x;
                float down = xy.y / size.y;
                float4 c = float4(0.0);

                bool clear_ = kind < 0.5;
                bool cloudy = kind > 0.5 && kind < 1.5;
                bool fog = kind > 1.5 && kind < 2.5;
                bool wet = kind > 2.5 && kind < 3.5;
                bool snowing = kind > 3.5 && kind < 4.5;
                bool storm = kind > 4.5;

                // The air itself.
                float3 high = float3(0.45, 0.68, 0.98);
                if (cloudy) high = float3(0.60, 0.69, 0.82);
                if (fog) high = float3(0.80, 0.83, 0.87);
                if (wet) high = float3(0.47, 0.57, 0.72);
                if (snowing) high = float3(0.66, 0.76, 0.91);
                if (storm) high = float3(0.52, 0.54, 0.70);
                if (night > 0.5 && !storm) high = float3(0.52, 0.50, 0.78);
                c = over(c, high, mix(0.85, 0.12, smoothstep(0.05, 0.95, down)));

                if (clear_ && night < 0.5) {
                    float2 sun = float2(0.84, 0.16);
                    float2 v = uv - sun;
                    float d = length(v);
                    // Measured from straight up, where the join of the angle is off the screen.
                    float angle = atan(v.x, v.y);
                    float rays = noise(float2(angle * 7.0 + time * 0.12, time * 0.05)) *
                                 noise(float2(angle * 17.0 - time * 0.09, 4.0));
                    c = over(c, float3(1.0, 0.78, 0.36), rays * 1.4 * exp(-d * 1.5));
                    c = over(c, float3(1.0, 0.80, 0.42), 0.75 * exp(-d * 3.2));
                    c = over(c, float3(1.0, 0.97, 0.86), smoothstep(0.11, 0.085, d));
                    c = clouds(c, uv, 0.34, float3(1.0), float3(0.86, 0.90, 0.97), 0.018, 2.4, 0.8);
                }
                if (clear_ && night > 0.5) {
                    float2 cell = floor(uv * 26.0);
                    float2 at = float2(hash(cell), hash(cell + 3.0)) * 0.7 + 0.15;
                    float twinkle = 0.55 + 0.45 * sin(time * (1.0 + hash(cell)) + hash(cell + 5.0) * 6.28);
                    float star = smoothstep(0.09, 0.02, distance(fract(uv * 26.0), at)) * step(0.8, hash(cell + 9.0));
                    c = over(c, float3(1.0), star * twinkle * (1.0 - down));
                    float2 moon = uv - float2(0.82, 0.20);
                    c = over(c, float3(0.93, 0.93, 1.0), 0.6 * exp(-length(moon) * 7.0));
                    float disc = smoothstep(0.075, 0.068, length(moon));
                    disc *= smoothstep(0.062, 0.070, length(moon - float2(0.034, -0.024)));
                    c = over(c, float3(1.0, 0.98, 0.92), disc);
                }
                if (cloudy || wet || storm || snowing) {
                    float3 lit = float3(1.0, 0.99, 0.98);
                    float3 shade = float3(0.66, 0.72, 0.83);
                    if (wet) shade = float3(0.48, 0.55, 0.69);
                    if (storm) { lit = float3(0.78, 0.78, 0.88); shade = float3(0.34, 0.35, 0.52); }
                    float pace = storm ? 0.07 : 0.028;
                    c = clouds(c, uv + float2(4.0, 0.0), 0.52, lit, shade, pace * 0.5, 1.6, 0.75);
                    c = clouds(c, uv, 0.56, lit, shade, pace, 2.7, 0.9);
                }
                if (fog) {
                    for (int i = 0; i < 3; i++) {
                        float k = float(i);
                        float band = fbm(float2(uv.x * (1.4 + k) + time * (0.05 - 0.035 * k), uv.y * (4.0 + k) + k * 5.0));
                        float off = (down - (0.22 + 0.27 * k)) * 4.2;
                        float where_ = exp(-off * off);
                        c = over(c, float3(0.99, 0.98, 0.98), smoothstep(0.3, 0.75, band) * where_ * 0.95);
                    }
                }
                if (storm) {
                    // One soft double pulse every few seconds: it only brightens, and never strobes.
                    float period = 7.0;
                    float n = floor(time / period);
                    float t = time - n * period - hash(float2(n, 5.0)) * 4.0;
                    float flash = t > 0.0 ? exp(-t * 7.0) + 0.7 * exp(-(t - 0.35) * (t - 0.35) * 81.0) : 0.0;
                    if (flash > 0.01) {
                        float from = 0.2 + 0.6 * hash(float2(n, 8.0));
                        float path = from + (fbm(float2(uv.y * 7.0, n)) - 0.5) * 0.35;
                        float bolt = exp(-abs(uv.x - path) * 220.0) * (1.0 - smoothstep(0.45, 0.62, down));
                        c = over(c, float3(0.93, 0.92, 1.0), flash * 0.45 * (1.0 - down));
                        c = over(c, float3(1.0), bolt * flash * 1.3);
                    }
                }
                return c;
            }
            """.trimIndent()
    }
}
