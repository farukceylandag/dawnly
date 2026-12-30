package app.dawnly.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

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

    fun load(): List<Entry> =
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

    private fun save(entries: List<Entry>) {
        val all = JSONArray()
        entries.take(MOST).forEach {
            all.put(
                JSONObject()
                    .put("app", it.app)
                    .put("text", it.text)
                    .put("url", it.url)
                    .put("time", it.time),
            )
        }
        preferences.edit().putString(KEY, all.toString()).apply()
    }

    private companion object {
        const val KEY = "entries"
        const val MOST = 100
    }
}
