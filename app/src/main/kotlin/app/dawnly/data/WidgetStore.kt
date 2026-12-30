package app.dawnly.data

import android.content.Context
import java.io.File
import java.time.LocalDate

/** What the owner put on each of their own widgets, by the widget's number. */
class WidgetStore(
    private val context: Context,
) {
    private val kept = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun photo(id: Int) = File(context.filesDir, "widget-$id.jpg")

    fun countdown(id: Int): Pair<String, LocalDate>? {
        val date = kept.getString("date $id", null) ?: return null
        val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        return kept.getString("title $id", "").orEmpty() to day
    }

    fun keepCountdown(
        id: Int,
        title: String,
        date: LocalDate,
    ) = kept
        .edit()
        .putString("title $id", title)
        .putString("date $id", date.toString())
        .apply()

    fun todo(id: Int): List<String> =
        kept
            .getString("todo $id", "")
            .orEmpty()
            .lines()
            .filter { it.isNotBlank() }

    fun keepTodo(
        id: Int,
        items: List<String>,
    ) = kept.edit().putString("todo $id", items.joinToString("\n")).apply()

    fun forget(id: Int) {
        photo(id).delete()
        kept
            .edit()
            .remove("title $id")
            .remove("date $id")
            .remove("todo $id")
            .apply()
    }
}
