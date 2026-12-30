package app.dawnly.data

import android.content.Context
import android.content.SharedPreferences
import app.dawnly.R
import app.dawnly.core.Folder
import app.dawnly.core.Grid
import app.dawnly.core.Item
import app.dawnly.core.Shelf
import app.dawnly.core.Sky
import app.dawnly.core.toBottom
import app.dawnly.ui.Background
import app.dawnly.ui.Style
import app.dawnly.ui.Tone
import app.dawnly.ui.home.IconStyle
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** A prompt the user saved, optionally tied to one AI app. */
data class Command(
    val name: String,
    val prompt: String,
    val app: String,
)

/** Something the user collected to send later. */
data class BasketItem(
    val text: String = "",
    val image: String = "",
)

/** What the first home page can show or leave out. */
enum class HomePart { CLOCK, GREETING, CARDS, COPIED, APPS }

/** What one of the two small cards on the home screen shows. */
enum class HomeTile(
    val label: Int,
) {
    AUTO(R.string.automatic),
    EVENT(R.string.next_event),
    ALARM(R.string.alarm_label),
    BATTERY(R.string.battery_label),
    WEATHER(R.string.weather),
    NOTIFICATIONS(R.string.today),
    STORAGE(R.string.free_space),
}

/** What a swipe down or a double tap on the home screen can do. */
enum class HomeGesture(
    val label: Int,
) {
    NONE(R.string.nothing),
    APPS(R.string.apps_title),
    TODAY(R.string.today),
    ASK(R.string.widget_ask),
    TALK(R.string.widget_talk),
    NEWS(R.string.news),
}

/** The user's own choices. */
class UserStore(
    context: Context,
) {
    private val preferences = context.getSharedPreferences("user", Context.MODE_PRIVATE)

    init {
        // Whoever lays out pages reads the owner's settings first, so the grid is set here.
        Grid.columns = columns
    }

    /** Every setting as text, to keep in a file. Widgets and what was last asked stay behind. */
    fun backup(): String {
        val all = JSONObject()
        preferences.all.filterKeys { it !in NOT_KEPT }.forEach { (key, value) ->
            val kind =
                when (value) {
                    is String -> "s"
                    is Boolean -> "b"
                    is Int -> "i"
                    is Long -> "l"
                    is Set<*> -> "set"
                    else -> return@forEach
                }
            all.put(key, JSONObject().put("t", kind).put("v", if (value is Set<*>) JSONArray(value) else value))
        }
        return all.toString()
    }

    /** Puts a [backup] back in place of the settings. False, with nothing changed, if the text is not one. */
    fun restore(text: String): Boolean {
        val editor = preferences.edit().clear()
        try {
            val all = JSONObject(text)
            if (!all.has(HOME)) return false
            all
                .keys()
                .asSequence()
                .filter { it !in NOT_KEPT }
                .forEach { put(editor, it, all.getJSONObject(it)) }
        } catch (_: JSONException) {
            return false
        }
        editor.apply()
        // An older backup still has the pages that laid themselves out; this goes before the widgets do.
        dropArranged()
        // A widget's number means nothing on another phone, or after it was removed here.
        home = home?.filter { it.widget == null }
        Grid.columns = columns
        return true
    }

    /**
     * Pages of apps used to be laid out by themselves, and the list beside home does that now. Pages with a
     * widget stay; what was there before is kept under another name.
     */
    fun dropArranged() {
        if (preferences.getBoolean(LISTED, false)) return
        val pages = home
        if (pages != null) {
            preferences.edit().putString(HOME_BEFORE, preferences.getString(HOME, null)).apply()
            val widgetPages = pages.filter { it.widget != null }.mapTo(HashSet()) { it.page }
            home = pages.filter { it.page in widgetPages }
        }
        preferences.edit().putBoolean(LISTED, true).apply()
    }

    var swipeDown: HomeGesture
        get() = gesture("swipeDown")
        set(value) = preferences.edit().putString("swipeDown", value.name).apply()

    var doubleTap: HomeGesture
        get() = gesture("doubleTap")
        set(value) = preferences.edit().putString("doubleTap", value.name).apply()

    private fun gesture(key: String) =
        HomeGesture.entries.find { it.name == preferences.getString(key, null) } ?: HomeGesture.NONE

    var font: Style.Font
        get() = Style.Font.entries.find { it.name == preferences.getString("font", null) } ?: Style.Font.GEIST
        set(value) = preferences.edit().putString("font", value.name).apply()

    /** Hidden apps then stay out of search and open only after the phone's lock. */
    var lockHidden: Boolean
        get() = preferences.getBoolean("lockHidden", false)
        set(value) = preferences.edit().putBoolean("lockHidden", value).apply()

    /** Icons drawn in one colour, where an app ships such a mark. */
    var oneColour: Boolean
        get() = preferences.getBoolean("oneColour", false)
        set(value) = preferences.edit().putBoolean("oneColour", value).apply()

    /** Looks kept under a number, to go back to. */
    var looks: List<String>
        get() =
            runCatching { JSONArray(preferences.getString("looks", "[]")) }
                .map { kept -> List(kept.length()) { kept.getString(it) } }
                .getOrDefault(emptyList())
        set(value) = preferences.edit().putString("looks", JSONArray(value).toString()).apply()

    /** How things look right now, as text. */
    fun look(): String {
        val all = JSONObject(backup())
        val look = JSONObject()
        LOOK_KEYS.forEach { key -> all.optJSONObject(key)?.let { look.put(key, it) } }
        // A photo is not kept with a look, so such a look leaves the ground as it finds it.
        if (background == Background.PHOTO) {
            look.remove(BACKGROUND)
        } else {
            look.put(BACKGROUND, JSONObject().put("t", "s").put("v", background.name))
        }
        return look.toString()
    }

    /** Puts a kept [look] on: what it does not mention goes back to how it came. */
    fun wear(look: String) {
        val editor = preferences.edit()
        // A look restored from a file may be anything at all.
        try {
            val all = JSONObject(look)
            LOOK_KEYS.forEach { key ->
                if (key != BACKGROUND || all.has(key)) editor.remove(key)
                all.optJSONObject(key)?.let { put(editor, key, it) }
            }
        } catch (_: JSONException) {
            return
        }
        editor.apply()
        Grid.columns = columns
    }

    private fun put(
        editor: SharedPreferences.Editor,
        key: String,
        one: JSONObject,
    ) {
        // A file from elsewhere may say anything: a value of another kind would fail at every start.
        if (one.getString("t") != KINDS[key]) return
        when (one.getString("t")) {
            "s" -> {
                editor.putString(key, one.getString("v"))
            }

            "b" -> {
                editor.putBoolean(key, one.getBoolean("v"))
            }

            "i" -> {
                editor.putInt(key, one.getInt("v"))
            }

            "set" -> {
                val values = one.getJSONArray("v")
                editor.putStringSet(key, List(values.length(), values::getString).toSet())
            }
        }
    }

    var columns: Int
        get() = preferences.getInt(COLUMNS, FEWEST).coerceIn(FEWEST, MOST)
        set(value) {
            preferences.edit().putInt(COLUMNS, value).apply()
            Grid.columns = value
        }

    /** 0 small, 1 as usual, 2 large. */
    var iconSize: Int
        get() = preferences.getInt(ICON_SIZE, 1).coerceIn(0, 2)
        set(value) = preferences.edit().putInt(ICON_SIZE, value).apply()

    var nameSize: Int
        get() = preferences.getInt(NAME_SIZE, 1).coerceIn(0, 2)
        set(value) = preferences.edit().putInt(NAME_SIZE, value).apply()

    /** Kept one day: it may quote a notification. */
    var lastQuestion: String
        get() {
            val age = System.currentTimeMillis() - preferences.getLong(LAST_QUESTION_AT, 0)
            if (age >
                TimeUnit.DAYS.toMillis(1)
            ) {
                preferences
                    .edit()
                    .remove(LAST_QUESTION)
                    .remove(LAST_QUESTION_AT)
                    .apply()
            }
            return preferences.getString(LAST_QUESTION, "").orEmpty()
        }
        set(value) =
            preferences
                .edit()
                .putString(LAST_QUESTION, value)
                .putLong(LAST_QUESTION_AT, System.currentTimeMillis())
                .apply()

    /** Null until the user picks, so that the known AI apps are shown. */
    var chosenApps: Set<String>?
        get() = preferences.getStringSet(APPS, null)
        set(value) = preferences.edit().putStringSet(APPS, value).apply()

    /** Groups and apps switched off in Today. Their cards are kept, only not shown. */
    var hiddenGroups: Set<String>
        get() = preferences.getStringSet(HIDDEN_GROUPS, null).orEmpty()
        set(value) = preferences.edit().putStringSet(HIDDEN_GROUPS, value).apply()

    var hiddenApps: Set<String>
        get() = preferences.getStringSet(HIDDEN_APPS, null).orEmpty()
        set(value) = preferences.edit().putStringSet(HIDDEN_APPS, value).apply()

    var homeTiles: List<HomeTile>
        get() {
            val names = preferences.getString(HOME_TILES, null).orEmpty().split(',')
            return List(2) { at -> HomeTile.entries.firstOrNull { it.name == names.getOrNull(at) } ?: HomeTile.AUTO }
        }
        set(value) = preferences.edit().putString(HOME_TILES, value.joinToString(",") { it.name }).apply()

    fun shows(card: Card) = card.group.name !in hiddenGroups && card.packageName !in hiddenApps

    var hiddenFromDrawer: Set<String>
        get() = preferences.getStringSet(HIDDEN_DRAWER, null).orEmpty()
        set(value) = preferences.edit().putStringSet(HIDDEN_DRAWER, value).apply()

    /** Tabs the user moved apps to, by component name. */
    var shelfOf: Map<String, String>
        get() =
            preferences.getStringSet(SHELF_OF, null).orEmpty().associate {
                it.substringBefore('=') to
                    it.substringAfter('=')
            }
        set(value) =
            preferences.edit().putStringSet(SHELF_OF, value.map { "${it.key}=${it.value}" }.toSet()).apply()

    /** The tab of the app list that was open last. Empty is the first one. */
    var lastShelf: String
        get() = preferences.getString(LAST_SHELF, "").orEmpty()
        set(value) = preferences.edit().putString(LAST_SHELF, value).apply()

    /** Folders of the app list, in the order they were made. */
    var folders: List<Folder>
        get() =
            read(FOLDERS) { json ->
                val apps = json.getJSONArray("apps")
                Folder(
                    Shelf.valueOf(json.getString("shelf")),
                    json.getString("name"),
                    List(apps.length()) { apps.getString(it) },
                )
            }
        set(value) =
            write(FOLDERS, value) {
                JSONObject().put("shelf", it.shelf.name).put("name", it.name).put("apps", JSONArray(it.apps))
            }

    /** What is on the home pages. Null until they are first laid out; empty is the user's choice. */
    var home: List<Item>?
        get() =
            if (!preferences.contains(HOME) || stored(HOME) == null) {
                null
            } else {
                val kept =
                    read(HOME) { json ->
                        val apps = json.getJSONArray("apps")
                        Item(
                            json.getInt("page"),
                            json.getInt("x"),
                            json.getInt("y"),
                            List(apps.length()) { apps.getString(it) },
                            json.getString("name"),
                            if (json.has("widget")) json.getInt("widget") else null,
                            json.getInt("width"),
                            json.getInt("height"),
                        )
                    }.filter {
                        (it.widget != null || it.apps.isNotEmpty()) &&
                            it.page in 0 until MOST_PAGES &&
                            it.width >= 1 && it.height >= 1 && it.x >= 0 && it.y >= 0 &&
                            it.x + it.width <= MOST && it.y + it.height <= Grid.ROWS
                    }
                // Pages kept before rows counted from the top of the screen sat against its bottom edge.
                if (preferences.getBoolean(ANCHORED, false)) kept else kept.toBottom()
            }
        set(value) =
            if (value == null) {
                preferences.edit().remove(HOME).apply()
            } else {
                preferences.edit().putBoolean(ANCHORED, true).apply()
                write(HOME, value) {
                    JSONObject()
                        .put("page", it.page)
                        .put("x", it.x)
                        .put("y", it.y)
                        .put("apps", JSONArray(it.apps))
                        .put("name", it.name)
                        .put("widget", it.widget)
                        .put("width", it.width)
                        .put("height", it.height)
                }
            }

    /** The widget being set up while the phone's own screens are in front. */
    var pendingWidget: Int
        get() = preferences.getInt(PENDING_WIDGET, 0)
        set(value) = preferences.edit().putInt(PENDING_WIDGET, value).apply()

    /** The one another app asked for, kept apart so that neither takes the other's number. */
    var pinWidget: Int
        get() = preferences.getInt(PIN_WIDGET, 0)
        set(value) = preferences.edit().putInt(PIN_WIDGET, value).apply()

    /** Which of the accent colours, counting from 0. */
    var accent: Int
        get() = preferences.getInt(ACCENT, 0)
        set(value) = preferences.edit().putInt(ACCENT, value).apply()

    var background: Background
        get() = Background.entries.find { it.name == preferences.getString(BACKGROUND, null) } ?: Background.SUNRISE
        set(value) = preferences.edit().putString(BACKGROUND, value.name).apply()

    /** What a widget stands on: the tone only where the tone is also behind the screens. */
    val widgetGround: Int
        get() = if (background == Background.SUNRISE) tone.widget else R.drawable.widget_ground_clear

    var tone: Tone
        get() = Tone.entries.find { it.name == preferences.getString(TONE, null) } ?: Tone.SUNRISE
        set(value) = preferences.edit().putString(TONE, value.name).apply()

    /** "C" or "F"; empty follows the country the phone is in. */
    var degrees: String
        get() = preferences.getString(DEGREES, "").orEmpty()
        set(value) = preferences.edit().putString(DEGREES, value).apply()

    var skyShown: Boolean
        get() = preferences.getBoolean(SKY, true)
        set(value) = preferences.edit().putBoolean(SKY, value).apply()

    /** What the owner took off the chat cards. */
    var hiddenOnCards: Set<String>
        get() = preferences.getStringSet("hiddenOnCards", null).orEmpty().toSet()
        set(value) = preferences.edit().putStringSet("hiddenOnCards", value).apply()

    /** Addresses of the news feeds listed on the news page. */
    var feeds: Set<String>
        get() = preferences.getStringSet("feeds", null).orEmpty().toSet()
        set(value) = preferences.edit().putStringSet("feeds", value).apply()

    /** Whose notifications are listed on the news page. */
    var newsApps: Set<String>
        get() = preferences.getStringSet("newsApps", null).orEmpty().toSet()
        set(value) = preferences.edit().putStringSet("newsApps", value).apply()

    var iconShape: IconStyle.Shape
        get() =
            IconStyle.Shape.entries.find { it.name == preferences.getString("iconShape", null) }
                ?: IconStyle.Shape.PHONE
        set(value) = preferences.edit().putString("iconShape", value.name).apply()

    /** The package of the chosen icon pack; empty for none. */
    var iconPack: String
        get() = preferences.getString("iconPack", "").orEmpty()
        set(value) = preferences.edit().putString("iconPack", value).apply()

    /** A sky picked by hand; null follows the weather outside. */
    var skyChoice: Sky?
        get() = Sky.entries.find { it.name == preferences.getString(SKY_CHOICE, null) }
        set(value) = preferences.edit().putString(SKY_CHOICE, value?.name).apply()

    var dots: Boolean
        get() = preferences.getBoolean(DOTS, true)
        set(value) = preferences.edit().putBoolean(DOTS, value).apply()

    var appNames: Boolean
        get() = preferences.getBoolean(APP_NAMES, true)
        set(value) = preferences.edit().putBoolean(APP_NAMES, value).apply()

    var hiddenParts: Set<HomePart>
        get() =
            preferences
                .getStringSet(HIDDEN_PARTS, null)
                .orEmpty()
                .mapNotNull { name -> HomePart.entries.find { it.name == name } }
                .toSet()
        set(value) = preferences.edit().putStringSet(HIDDEN_PARTS, value.map { it.name }.toSet()).apply()

    /** True once the first-run screens are done. */
    var welcomed: Boolean
        get() = preferences.getBoolean(WELCOMED, false)
        set(value) = preferences.edit().putBoolean(WELCOMED, value).apply()

    var commands: List<Command>
        get() = read(COMMANDS) { Command(it.getString("name"), it.getString("prompt"), it.optString("app")) }
        set(value) =
            write(COMMANDS, value) {
                JSONObject().put("name", it.name).put("prompt", it.prompt).put("app", it.app)
            }

    var basket: List<BasketItem>
        get() = read(BASKET) { BasketItem(it.optString("text"), it.optString("image")) }
        set(value) = write(BASKET, value) { JSONObject().put("text", it.text).put("image", it.image) }

    /** Nothing kept, or what was kept cannot be read at all. */
    private fun stored(key: String) = runCatching { JSONArray(preferences.getString(key, "[]")) }.getOrNull()

    /** An entry this version cannot read is left out rather than taking the screen down with it. */
    private fun <T> read(
        key: String,
        parse: (JSONObject) -> T,
    ): List<T> {
        val array = stored(key) ?: return emptyList()
        return List(array.length()) { it }.mapNotNull { runCatching { parse(array.getJSONObject(it)) }.getOrNull() }
    }

    private fun <T> write(
        key: String,
        value: List<T>,
        format: (T) -> JSONObject,
    ) {
        preferences.edit().putString(key, JSONArray(value.map(format)).toString()).apply()
    }

    private companion object {
        const val FEWEST = 4
        const val MOST = 5
        const val MOST_PAGES = 100
        const val LAST_QUESTION = "lastQuestion"
        val NOT_KEPT = setOf(HOME_BEFORE, "lastQuestion", "lastQuestionAt", "pendingWidget", "pinWidget")
        const val LAST_QUESTION_AT = "lastQuestionAt"
        const val APPS = "apps"
        const val WELCOMED = "welcomed"
        const val HOME_TILES = "homeTiles"
        const val HIDDEN_DRAWER = "hiddenFromDrawer"
        const val SHELF_OF = "shelfOf"
        const val FOLDERS = "folders"
        const val HOME = "home"
        const val HOME_BEFORE = "homeBefore"
        const val LISTED = "listPage"
        const val PENDING_WIDGET = "pendingWidget"
        const val PIN_WIDGET = "pinWidget"
        const val ACCENT = "accent"
        const val BACKGROUND = "background"
        const val ANCHORED = "sevenRows"
        const val TONE = "tone"
        const val COLUMNS = "columns"
        const val ICON_SIZE = "iconSize"
        const val NAME_SIZE = "nameSize"
        const val DEGREES = "degrees"
        const val SKY = "sky"
        const val APP_NAMES = "appNames"
        const val SKY_CHOICE = "skyChoice"
        const val DOTS = "dots"
        const val HIDDEN_PARTS = "hiddenParts"
        const val LAST_SHELF = "lastShelf"
        const val HIDDEN_GROUPS = "hiddenGroups"
        const val HIDDEN_APPS = "hiddenApps"
        const val COMMANDS = "commands"
        const val BASKET = "basket"

        /** What each setting is stored as. A backup is held to this. */
        val LOOK_KEYS =
            listOf(
                ACCENT,
                BACKGROUND,
                TONE,
                ICON_SIZE,
                NAME_SIZE,
                APP_NAMES,
                "iconShape",
                "iconPack",
                "font",
                "oneColour",
            )
        val KINDS =
            mapOf(
                BACKGROUND to "s",
                TONE to "s",
                DEGREES to "s",
                SKY_CHOICE to "s",
                LAST_SHELF to "s",
                FOLDERS to "s",
                HOME to "s",
                COMMANDS to "s",
                BASKET to "s",
                "iconShape" to "s",
                "iconPack" to "s",
                "swipeDown" to "s",
                "doubleTap" to "s",
                "font" to "s",
                "looks" to "s",
                "oneColour" to "b",
                LISTED to "b",
                "lockHidden" to "b",
                SKY to "b",
                DOTS to "b",
                APP_NAMES to "b",
                WELCOMED to "b",
                ANCHORED to "b",
                COLUMNS to "i",
                ICON_SIZE to "i",
                NAME_SIZE to "i",
                ACCENT to "i",
                APPS to "set",
                HIDDEN_GROUPS to "set",
                HIDDEN_APPS to "set",
                HIDDEN_DRAWER to "set",
                HIDDEN_PARTS to "set",
                SHELF_OF to "set",
                "hiddenOnCards" to "set",
                "feeds" to "set",
                "newsApps" to "set",
            )
    }
}
