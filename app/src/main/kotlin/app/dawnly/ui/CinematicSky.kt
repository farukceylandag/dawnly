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
 * The sky in depth: drifting lit cloud, sun rays, stars, layered rain and snow, fog and far lightning.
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
        // Worked out at a third of the size and scaled up: nine times less to do, and cloud is soft anyway.
        val smallWidth = width / SHRINK
        val smallHeight = height / SHRINK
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
        const val SHRINK = 3
        const val TIME_WRAP = 600f

        // kind follows the order of Sky: clear, cloudy, fog, rain, snow, storm.
        @Language("AGSL")
        val SOURCE =
            """
            uniform float2 size;
            uniform float time;
            uniform float kind;
            uniform float night;

            float hash(float2 p) {
                // No sine: large inputs would lose their precision and turn the noise into blocks.
                float3 q = fract(float3(p.x, p.y, p.x) * 0.1031);
                q += dot(q, float3(q.y, q.z, q.x) + 33.33);
                return fract((q.x + q.y) * q.z);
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
                float height_ = 1.0 - smoothstep(0.35, 0.85, uv.y);
                return over(c, mix(shade, lit, top), a * height_ * strength);
            }

            float rain(float2 uv, float columns, float speed, float length_) {
                float2 p = float2((uv.x + uv.y * 0.16) * columns, uv.y * columns * 0.12);
                float column = floor(p.x);
                float y = fract(p.y - time * speed * (0.8 + 0.4 * hash(float2(column, 1.0))) + hash(float2(column, 2.0)));
                float across = smoothstep(0.12, 0.0, abs(fract(p.x) - 0.5));
                return across * smoothstep(1.0 - length_, 1.0, y) * step(0.35, hash(float2(column, 3.0)));
            }

            float snow(float2 uv, float cells, float speed, float grow) {
                float2 p = uv * cells;
                p.y -= time * speed;
                p.x += sin(time * 0.7 + p.y * 1.3) * 0.25;
                float2 cell = floor(p);
                float2 at = float2(hash(cell), hash(cell + 7.0)) * 0.6 + 0.2;
                float d = distance(fract(p), at);
                return smoothstep(grow, grow * 0.35, d) * step(0.45, hash(cell + 13.0));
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
                if (storm) high = float3(0.45, 0.47, 0.64);
                if (night > 0.5 && !storm) high = float3(0.52, 0.50, 0.78);
                c = over(c, high, mix(0.85, 0.12, smoothstep(0.05, 0.95, down)));

                if (clear_ && night < 0.5) {
                    float2 sun = float2(0.84, 0.16);
                    float2 v = uv - sun;
                    float d = length(v);
                    float angle = atan(v.y, v.x);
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
                        float where_ = exp(-pow((down - (0.22 + 0.27 * k)) * 4.2, 2.0));
                        c = over(c, float3(0.99, 0.98, 0.98), smoothstep(0.3, 0.75, band) * where_ * 0.95);
                    }
                }
                if (wet || storm) {
                    float3 water = float3(0.93, 0.96, 1.0);
                    c = over(c, water, rain(uv, 70.0, 1.5, 0.45) * 0.45);
                    c = over(c, water, rain(uv + 0.37, 42.0, 2.1, 0.40) * 0.65);
                    c = over(c, float3(0.35, 0.45, 0.66), rain(uv + 0.71, 26.0, 2.6, 0.35) * 0.45);
                }
                if (snowing) {
                    float flakes = snow(uv, 22.0, 0.9, 0.10) * 0.7 + snow(uv + 3.1, 13.0, 0.7, 0.13) * 0.85 +
                                   snow(uv + 8.7, 7.0, 0.6, 0.16);
                    c = over(c, float3(1.0), flakes);
                }
                if (storm) {
                    // One soft double pulse every few seconds: it only brightens, and never strobes.
                    float period = 7.0;
                    float n = floor(time / period);
                    float t = time - n * period - hash(float2(n, 5.0)) * 4.0;
                    float flash = t > 0.0 ? exp(-t * 7.0) + 0.7 * exp(-pow((t - 0.35) * 9.0, 2.0)) : 0.0;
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
