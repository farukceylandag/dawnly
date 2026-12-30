package app.dawnly.ui.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.LinearLayout
import android.widget.Toast
import app.dawnly.R
import app.dawnly.data.WidgetStore
import app.dawnly.ui.Style
import app.dawnly.ui.showScreen
import java.io.File
import java.io.IOException
import java.time.DateTimeException
import java.time.LocalDate
import kotlin.concurrent.thread

/** Where a picture, a countdown or a list widget is filled in, when it is placed or tapped. */
class WidgetSetupActivity : Activity() {
    private val style by lazy { Style(this) }
    private val store by lazy { WidgetStore(this) }
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        // Any app can start this page: it serves only widgets of ours.
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)
        if (info?.provider?.packageName != packageName) return finish()
        val list = showScreen(style)
        when (info.provider.className) {
            PhotoWidget::class.java.name -> photo(list)
            CountdownWidget::class.java.name -> countdown(list)
            TodoWidget::class.java.name -> todo(list)
            else -> finish()
        }
    }

    private fun title(
        list: LinearLayout,
        words: Int,
    ) = list.addView(style.text(getString(words), Style.Text.DISPLAY, Style.Weight.STRONG))

    private fun photo(list: LinearLayout) {
        title(list, R.string.widget_photo)
        val pick =
            style.button(getString(R.string.choose_picture), drawable = R.drawable.ic_add) {
                val images = Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                try {
                    startActivityForResult(images.addCategory(Intent.CATEGORY_OPENABLE), PICK)
                } catch (_: ActivityNotFoundException) {
                    failed()
                }
            }
        list.addView(pick, style.below(16))
    }

    @Deprecated("The platform has no other way to hear them without a library")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        val picked = data?.data ?: return
        if (requestCode != PICK || resultCode != RESULT_OK) return
        thread {
            val kept = keep(picked)
            runOnUiThread { if (kept) done() else failed() }
        }
    }

    /** A copy small enough to hand to the home screen, which holds the whole picture in memory. */
    private fun keep(picked: Uri): Boolean =
        try {
            val bitmap =
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, picked)) { decoder, info, _ ->
                    val scale = minOf(1f, WIDEST / maxOf(info.size.width, info.size.height).toFloat())
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1),
                    )
                }
            // Written aside first, so that a failed write leaves the old picture.
            val aside = File.createTempFile("photo", ".new", filesDir)
            val whole = aside.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            (whole && aside.renameTo(store.photo(id))).also { aside.delete() }
        } catch (_: IOException) {
            false
        } catch (_: RuntimeException) {
            // Another app's provider can fail in any way.
            false
        }

    private fun countdown(list: LinearLayout) {
        title(list, R.string.widget_countdown)
        val (name, date) = store.countdown(id) ?: ("" to LocalDate.now().plusWeeks(1))
        val words = style.field(getString(R.string.countdown_name), name, maxLines = 1)
        list.addView(words, style.below(16))
        val row = style.row()

        fun number(
            hint: Int,
            value: Int,
        ) = style.field(getString(hint), "$value", maxLines = 1).also {
            it.inputType = InputType.TYPE_CLASS_NUMBER
            row.addView(it, style.filling(gap = 4))
        }
        val day = number(R.string.day, date.dayOfMonth)
        val month = number(R.string.month, date.monthValue)
        val year = number(R.string.year, date.year)
        list.addView(row, style.below(8))
        save(list) {
            val chosen =
                try {
                    LocalDate.of("${year.text}".toInt(), "${month.text}".toInt(), "${day.text}".toInt())
                } catch (_: NumberFormatException) {
                    null
                } catch (_: DateTimeException) {
                    null
                }
            if (chosen == null) {
                Toast.makeText(this, R.string.no_such_day, Toast.LENGTH_LONG).show()
            } else {
                store.keepCountdown(id, "${words.text}".trim(), chosen)
                done()
            }
        }
    }

    private fun todo(list: LinearLayout) {
        title(list, R.string.widget_todo)
        val items = store.todo(id).joinToString("\n")
        val field = style.field(getString(R.string.todo_hint), items, minLines = 4, maxLines = 12)
        list.addView(field, style.below(16))
        save(list) {
            store.keepTodo(id, "${field.text}".lines().map { it.trim() }.filter { it.isNotEmpty() })
            done()
        }
    }

    private fun save(
        list: LinearLayout,
        keep: () -> Unit,
    ) = list.addView(
        style.button(getString(R.string.save), drawable = R.drawable.ic_check) { keep() },
        style.below(16),
    )

    private fun done() {
        OwnWidget.update(this)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        finish()
    }

    private fun failed() = Toast.makeText(this, R.string.photo_failed, Toast.LENGTH_LONG).show()

    private companion object {
        const val PICK = 1
        const val WIDEST = 720
        const val QUALITY = 88
    }
}
