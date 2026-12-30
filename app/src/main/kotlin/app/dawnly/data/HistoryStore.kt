package app.dawnly.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** What was sent from here and which chat links were saved. It stays on the phone, newest first. */
class HistoryStore(
    context: Context,
) {
    /** [url] is empty for something sent. */
    data class Entry(
        val app: String,
        val text: String,
        val url: String,
        val time: Long,
    )

    private val preferences = context.getSharedPreferences("history", Context.MODE_PRIVATE)

    /** Sent words go after a week; a saved link stays until it is removed. */
    fun load(now: Long = System.currentTimeMillis()): List<Entry> =
        stored().filter { it.url.isNotEmpty() || now - it.time <= KEEP_MILLIS }

    private fun stored(): List<Entry> =
        try {
            val all = JSONArray(preferences.getString(KEY, "[]"))
            List(all.length()) { at ->
                val one = all.getJSONObject(at)
                Entry(one.getString("app"), one.getString("text"), one.getString("url"), one.getLong("time"))
            }
        } catch (_: JSONException) {
            emptyList()
        }

    /** A link saved again moves to the top rather than showing twice. */
    fun add(entry: Entry) = save(listOf(entry) + load().filterNot { entry.url.isNotEmpty() && it.url == entry.url })

    fun remove(entry: Entry) = save(load() - entry)

    fun clear() = preferences.edit().clear().apply()

    private fun save(all: List<Entry>) {
        // Links and sent words are counted apart, so that many sends do not push a saved link out.
        val entries =
            all
                .groupBy { it.url.isEmpty() }
                .values
                .flatMap { it.take(MOST) }
                .sortedByDescending { it.time }
        val json = JSONArray()
        entries.forEach {
            json.put(
                JSONObject()
                    .put("app", it.app)
                    .put("text", it.text.take(LONGEST))
                    .put("url", it.url)
                    .put("time", it.time),
            )
        }
        preferences.edit().putString(KEY, json.toString()).apply()
    }

    private companion object {
        const val KEY = "entries"
        const val MOST = 100
        const val LONGEST = 2000
        val KEEP_MILLIS = TimeUnit.DAYS.toMillis(7)
    }
}
