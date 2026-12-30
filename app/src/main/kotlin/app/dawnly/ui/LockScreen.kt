package app.dawnly.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.view.View
import android.view.WindowManager
import app.dawnly.core.Sky
import app.dawnly.data.UserStore
import java.io.IOException
import kotlin.concurrent.thread

/**
 * Puts the chosen ground, with the sky as it is now, behind the phone's lock screen. The clock and the
 * rest of that screen stay the system's. [done] is told on the main thread whether it worked.
 */
fun Context.setLockScreen(
    sky: Sky?,
    done: (Boolean) -> Unit,
) {
    // The lock screen stands upright, however this screen is turned or split right now.
    val screen = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
    val width = minOf(screen.width(), screen.height())
    val height = maxOf(screen.width(), screen.height())
    val wallpapers = WallpaperManager.getInstance(applicationContext)
    // Decoding and rasterising a whole screen take long enough to freeze a tap; views draw on the main thread.
    thread {
        val photo =
            if (UserStore(this).background == Background.PHOTO) BitmapFactory.decodeFile(photoFile(this).path) else null
        mainExecutor.execute {
            val node = record(width, height) { canvas -> paint(canvas, width, height, photo, sky) }
            thread {
                val picture = rasterise(node)
                photo?.recycle()
                val set =
                    picture != null &&
                        try {
                            wallpapers.setBitmap(picture, null, false, WallpaperManager.FLAG_LOCK) != 0
                        } catch (_: IOException) {
                            false
                        } catch (_: SecurityException) {
                            // A phone owned by a company may not allow it.
                            false
                        }
                mainExecutor.execute { done(set) }
            }
        }
    }
}

private fun Context.paint(
    canvas: Canvas,
    width: Int,
    height: Int,
    photo: Bitmap?,
    sky: Sky?,
) {
    if (photo != null) {
        canvas.drawCovering(photo, width, height)
    } else {
        val ground = Style(this).backdrop(opaque = true)
        ground.setBounds(0, 0, width, height)
        ground.draw(canvas)
    }
    if (sky == null) return
    val weather = SkyView(this)
    weather.sky = sky
    weather.measure(exactly(width), exactly(height))
    weather.layout(0, 0, width, height)
    weather.draw(canvas)
}

private fun exactly(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)

private fun Canvas.drawCovering(
    photo: Bitmap,
    width: Int,
    height: Int,
) {
    val scale = maxOf(width.toFloat() / photo.width, height.toFloat() / photo.height)
    val left = ((photo.width - width / scale) / 2).toInt()
    val top = ((photo.height - height / scale) / 2).toInt()
    val part = Rect(left, top, photo.width - left, photo.height - top)
    drawBitmap(photo, part, Rect(0, 0, width, height), null)
}

private fun record(
    width: Int,
    height: Int,
    draw: (Canvas) -> Unit,
): RenderNode {
    val node = RenderNode("lock")
    node.setPosition(0, 0, width, height)
    draw(node.beginRecording())
    node.endRecording()
    return node
}

/** The glass and the sky are drawn by shaders, which only the graphics processor can run. */
private fun rasterise(node: RenderNode): Bitmap? {
    val usage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
    val reader = ImageReader.newInstance(node.width, node.height, PixelFormat.RGBA_8888, 1, usage)
    val renderer = HardwareRenderer()
    return try {
        renderer.setSurface(reader.surface)
        renderer.setContentRoot(node)
        renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
        reader.acquireNextImage()?.use { image ->
            image.hardwareBuffer?.use { buffer ->
                Bitmap
                    .wrapHardwareBuffer(buffer, ColorSpace.get(ColorSpace.Named.SRGB))
                    ?.copy(Bitmap.Config.ARGB_8888, false)
            }
        }
    } finally {
        renderer.destroy()
        reader.close()
    }
}
