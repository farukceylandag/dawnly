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
import android.view.WindowManager
import app.dawnly.data.UserStore
import java.io.File
import java.io.IOException

/** What the home screen and the app list stand on, when it is not the sunrise. */
enum class Background { SUNRISE, WALLPAPER, PHOTO }

/** A pale wash that keeps dark words readable on any picture. */
const val WASH = 0x80FFF3EC.toInt()

fun photoFile(context: Context) = File(context.filesDir, "background.jpg")

/** The phone's own wallpaper shows through a window that asks for it. */
fun Activity.showWallpaperIfChosen() {
    if (UserStore(this).background != Background.WALLPAPER) return
    window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
    window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
}

/**
 * A copy of the picked photo, no larger than the screen, so that it outlives the permission to read the
 * original. False if it could not be read. Slow: not for the main thread.
 */
fun keepPhoto(
    context: Context,
    picked: Uri,
): Boolean =
    try {
        val longest = context.resources.displayMetrics.run { maxOf(widthPixels, heightPixels) }
        val source = ImageDecoder.createSource(context.contentResolver, picked)
        val bitmap =
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val scale = minOf(1f, longest.toFloat() / maxOf(info.size.width, info.size.height))
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
        photoFile(context).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }

/** The kept photo filling its bounds, cropped about the middle, under the wash. */
class PhotoDrawable private constructor(
    private val photo: Bitmap,
) : Drawable() {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val part = Rect()

    override fun draw(canvas: Canvas) {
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
        /** Null if no photo is kept. */
        fun kept(context: Context): PhotoDrawable? =
            BitmapFactory.decodeFile(photoFile(context).path)?.let(::PhotoDrawable)
    }
}

private const val JPEG_QUALITY = 90
