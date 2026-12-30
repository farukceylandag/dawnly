package app.dawnly.data

import android.content.Context
import app.dawnly.core.Group
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Cards stay on the phone: one per notification, three days, 200 at most. */
class CardStore(
    context: Context,
) {
    private val preferences = context.getSharedPreferences("cards", Context.MODE_PRIVATE)

    /** When each card removed by hand was posted, by key. */
    private val removed = context.getSharedPreferences("removed", Context.MODE_PRIVATE)

    /** False when nothing changed, so that screens are not redrawn for a repeated update. */
    fun put(card: Card): Boolean {
        if (card.group != Group.LIVE && removed.getLong(card.key, 0) >= card.time) return false
        val json = card.toJson()
        if (preferences.getString(card.key, null) == json) return false
        preferences.edit().putString(card.key, json).apply()
        load() // the limits hold even if Today is never opened
        return true
    }

    /** A live card ends with its notification, the others stay until they expire. */
    fun onNotificationRemoved(key: String): Boolean {
        val card = preferences.getString(key, null)?.let { fromJson(key, it) }
        if (card?.group != Group.LIVE) return false
        preferences.edit().remove(key).apply()
        return true
    }

    /** Removals that happened while the listener was not bound are never reported, so catch up. */
    fun keepLive(active: Set<String>) {
        load().filter { it.group == Group.LIVE && it.key !in active }.forEach { onNotificationRemoved(it.key) }
    }

    /** Newest first. Expired, broken and surplus cards are deleted on the way. */
    fun load(now: Long = System.currentTimeMillis()): List<Card> {
        val entries = preferences.all.map { (key, value) -> key to fromJson(key, value as String) }
        val fresh =
            entries
                .mapNotNull { it.second }
                .filter { now - it.time <= KEEP_MILLIS }
                .sortedByDescending { it.time }
                .take(MAX_CARDS)
        val kept = fresh.mapTo(HashSet()) { it.key }
        val editor = preferences.edit()
        entries.filterNot { it.first in kept }.forEach { editor.remove(it.first) }
        editor.apply()
        return fresh
    }

    fun remove(keys: List<String>) {
        val editor = preferences.edit()
        val gone = removed.edit()
        val old = System.currentTimeMillis() - KEEP_MILLIS
        removed.all
            .filterValues { it as Long <= old }
            .keys
            .forEach { gone.remove(it) }
        keys.forEach { key ->
            val card = preferences.getString(key, null)?.let { fromJson(key, it) }
            if (card != null) gone.putLong(key, card.time)
            editor.remove(key)
        }
        editor.apply()
        gone.apply()
    }

    private fun Card.toJson() =
        JSONObject()
            .put("app", packageName)
            .put("group", group.name)
            .put("title", title)
            .put("text", text)
            .put("time", time)
            .toString()

    private fun fromJson(
        key: String,
        json: String,
    ): Card? =
        try {
            val value = JSONObject(json)
            Card(
                key = key,
                packageName = value.getString("app"),
                group = Group.valueOf(value.getString("group")),
                title = value.getString("title"),
                text = value.getString("text"),
                time = value.getLong("time"),
            )
        } catch (_: JSONException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private companion object {
        val KEEP_MILLIS = TimeUnit.DAYS.toMillis(3)
        const val MAX_CARDS = 200
    }
}
