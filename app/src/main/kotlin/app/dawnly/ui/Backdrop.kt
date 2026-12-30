package app.dawnly.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import app.dawnly.data.UserStore
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.math.sqrt

/** What the home screen and the app list stand on, when it is not the sunrise. */
enum class Background { SUNRISE, WALLPAPER, PHOTO, GLASS }

/** A pale wash that keeps dark words readable on any picture. */
const val WASH = 0x99FFF3EC.toInt()

/** Barely white: with the wallpaper blurred behind it, this reads as a sheet of clear glass. */
const val CLEAR = 0xA6FFFFFF.toInt()

private const val BLUR_DP = 24

fun photoFile(context: Context) = File(context.filesDir, "background.jpg")

/** The phone's own wallpaper shows through a window that asks for it. */
fun Activity.showWallpaperIfChosen() {
    val chosen = UserStore(this).background
    if (chosen != Background.WALLPAPER && chosen != Background.GLASS) return
    window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
    if (chosen == Background.GLASS) {
        // Phones that cannot blur show the wallpaper sharp under the same pale glass.
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.attributes =
            window.attributes.apply { blurBehindRadius = (BLUR_DP * resources.displayMetrics.density).toInt() }
    }
    window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
}

/**
 * A copy of the picked photo, just large enough to cover the screen, so that it outlives the permission
 * to read the original. The old copy stays until the new one is whole. False if it could not be read.
 * Slow: not for the main thread.
 */
fun keepPhoto(
    context: Context,
    picked: Uri,
): Boolean {
    val screen = context.resources.displayMetrics
    val fresh = File(context.filesDir, "background.new")
    return try {
        val source = ImageDecoder.createSource(context.contentResolver, picked)
        val bitmap =
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val width = info.size.width.toFloat()
                val height = info.size.height.toFloat()
                val cover = maxOf(screen.widthPixels / width, screen.heightPixels / height)
                // A panorama that covers the height would be huge.
                val most = sqrt(MOST_SCREENS * screen.widthPixels * screen.heightPixels / (width * height))
                val scale = minOf(1f, cover, most)
                decoder.setTargetSize(
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1),
                )
            }
        val whole = fresh.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        whole && fresh.renameTo(photoFile(context))
    } catch (_: IOException) {
        false
    } catch (_: RuntimeException) {
        // Another app's provider can fail in any way.
        false
    } finally {
        fresh.delete()
    }
}

/** The kept photo filling its bounds, cropped about the middle, under the wash. */
class PhotoDrawable private constructor() : Drawable() {
    private var photo: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val part = Rect()

    override fun draw(canvas: Canvas) {
        val photo = photo ?: return canvas.drawColor(UNLOADED)
        val scale = maxOf(bounds.width().toFloat() / photo.width, bounds.height().toFloat() / photo.height)
        val width = (bounds.width() / scale).toInt()
        val height = (bounds.height() / scale).toInt()
        val left = (photo.width - width) / 2
        val top = (photo.height - height) / 2
        part.set(left, top, left + width, top + height)
        canvas.drawBitmap(photo, part, bounds, paint)
        canvas.drawColor(WASH)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(filter: ColorFilter?) {
        paint.colorFilter = filter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE

    companion object {
        // One decoded photo serves every screen until the file changes.
        private var decoded: Pair<Long, Bitmap>? = null

        /** Null if no photo is kept. It is decoded off the main thread and drawn when ready. */
        fun kept(context: Context): PhotoDrawable? {
            val file = photoFile(context)
            if (!file.exists()) {
                decoded = null
                return null
            }
            val stamp = file.lastModified()
            val drawable = PhotoDrawable()
            drawable.photo = decoded?.takeIf { it.first == stamp }?.second
            if (drawable.photo == null) {
                val main = Handler(Looper.getMainLooper())
                thread {
                    val bitmap = BitmapFactory.decodeFile(file.path) ?: return@thread
                    main.post {
                        decoded = stamp to bitmap
                        drawable.photo = bitmap
                        drawable.invalidateSelf()
                    }
                }
            }
            return drawable
        }
    }
}

private const val JPEG_QUALITY = 90
private const val MOST_SCREENS = 2f
private const val UNLOADED = 0xFFFFF3EC.toInt()
