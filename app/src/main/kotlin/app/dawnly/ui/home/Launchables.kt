package app.dawnly.ui.home

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.view.ViewGroup
import android.widget.Toast
import app.dawnly.R
import app.dawnly.notify.DawnlyListener
import app.dawnly.ui.Style
import java.text.Collator

/** The apps that can be opened from a launcher, by component name, and the ways to open them. */
class Launchables(
    private val activity: Activity,
) {
    private val launcher = activity.getSystemService(LauncherApps::class.java)
    private val icons = HashMap<String, Drawable>()
    private var look = IconStyle(activity)
    private val users = activity.getSystemService(UserManager::class.java)

    /** In the order of their names. */
    var all: Map<String, LauncherActivityInfo> = emptyMap()
        private set

    /** Shortcuts other apps asked to have on the home pages. Only the home app can see them. */
    private var pinned: Map<String, ShortcutInfo> = emptyMap()

    /** An app or a shortcut that can be shown and opened right now. */
    fun has(id: String) = id in all || id in pinned

    /** Apps come and go while we are away, so this is asked again each time a screen returns. */
    fun load() {
        // ponytail: icons load on the main thread; move them off if a phone needs it
        val order = Collator.getInstance(activity.resources.configuration.locales[0])
        all =
            launcher.profiles
                .flatMap { launcher.getActivityList(null, it) }
                .map { it to it.label.toString() }
                .sortedWith { a, b -> order.compare(a.second, b.second) }
                .associate { idOf(it.first) to it.first }
        icons.clear()
        look = IconStyle(activity)
        pinned = loadPinned()
    }

    /** The name an app is kept under: apps of a work or private profile say which. */
    fun idOf(app: LauncherActivityInfo): String {
        val name = app.componentName.flattenToString()
        return if (app.user == Process.myUserHandle()) name else "$name#${users.getSerialNumberForUser(app.user)}"
    }

    /** The other profiles on the phone, and whether each is switched off or locked. */
    fun otherProfiles(): List<Pair<UserHandle, Boolean>> =
        launcher.profiles.filter { it != Process.myUserHandle() }.map { it to users.isQuietModeEnabled(it) }

    fun isPrivate(profile: UserHandle): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
            launcher.getLauncherUserInfo(profile)?.userType == UserManager.USER_TYPE_PROFILE_PRIVATE

    /** Only the home app may do this; the phone asks for its lock itself when it wants it. */
    fun setQuiet(
        profile: UserHandle,
        quiet: Boolean,
    ) {
        try {
            users.requestQuietModeEnabled(quiet, profile)
        } catch (_: SecurityException) {
            refused()
        }
    }

    private fun loadPinned(): Map<String, ShortcutInfo> {
        val query = LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        return try {
            launcher.getShortcuts(query, Process.myUserHandle()).orEmpty().associateBy(::shortcutId)
        } catch (_: IllegalStateException) {
            emptyMap()
        } catch (_: SecurityException) {
            emptyMap()
        }
    }

    /** The same app under the name it has now: an update or an icon change renames what is opened. */
    fun current(id: String): String =
        if (id in all) {
            id
        } else {
            all.keys.find {
                it.substringBefore('/') == id.substringBefore('/') &&
                    it.substringAfter('#', "") == id.substringAfter('#', "")
            } ?: id
        }

    fun icon(id: String): Drawable? = all[id]?.let { icons.getOrPut(id) { styled(it) } }

    private fun styled(app: LauncherActivityInfo) = look.apply(app.componentName, app.getBadgedIcon(0))

    /** A drawable of its own, for a picture that resizes it. */
    fun freshIcon(id: String): Drawable? = all[id]?.let(::styled) ?: pinned[id]?.let(::picture)

    private fun picture(shortcut: ShortcutInfo): Drawable? =
        try {
            launcher.getShortcutBadgedIconDrawable(shortcut, 0)
        } catch (_: IllegalStateException) {
            null
        } catch (_: SecurityException) {
            null
        }

    /** How many notifications of this app wait. */
    fun waiting(id: String) = DawnlyListener.waiting[id.substringBefore('/')] ?: 0

    /** Waiting in any of these, each app counted once however many icons it has. */
    fun waiting(ids: Iterable<String>) = ids.distinctBy { it.substringBefore('/') }.sumOf(::waiting)

    /** A fresh icon, dotted when something is waiting and dots are wanted. */
    fun face(
        id: String,
        style: Style,
        dots: Boolean,
    ): Drawable? {
        val picture = freshIcon(id) ?: return null
        val count = if (dots) waiting(id) else 0
        return if (count > 0) style.dotted(picture, count) else picture
    }

    /** What a screen reader says for a cell that may wear a dot. */
    fun spoken(
        name: CharSequence,
        dotted: Boolean,
    ): CharSequence = if (dotted) activity.getString(R.string.new_in, name) else name

    /**
     * The app's own shortcuts, as rows for its sheet. The phone only tells the home app about them,
     * so there are none until Dawnly is that.
     */
    fun addShortcuts(
        id: String,
        style: Style,
        body: ViewGroup,
        close: () -> Unit,
    ) {
        val app = all[id] ?: return
        if (!launcher.hasShortcutHostPermission()) return
        val query =
            LauncherApps
                .ShortcutQuery()
                .setPackage(app.componentName.packageName)
                .setActivity(app.componentName)
                .setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC,
                )
        val found =
            try {
                launcher.getShortcuts(query, app.user).orEmpty()
            } catch (_: IllegalStateException) {
                emptyList()
            } catch (_: SecurityException) {
                emptyList()
            }
        found.filter { it.isEnabled }.sortedBy { it.rank }.take(SHORTCUTS).forEach { shortcut ->
            val words = (shortcut.shortLabel ?: shortcut.longLabel ?: return@forEach).toString()
            val picture =
                try {
                    launcher.getShortcutIconDrawable(shortcut, 0)?.let(style::onInk)
                } catch (_: IllegalStateException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            val row =
                style.link(words, picture = picture) {
                    close()
                    try {
                        launcher.startShortcut(shortcut, null, null)
                    } catch (_: ActivityNotFoundException) {
                        refused()
                    } catch (_: IllegalStateException) {
                        refused()
                    } catch (_: SecurityException) {
                        refused()
                    }
                }
            body.addView(row, style.below(8))
        }
    }

    fun name(id: String): String = (all[id]?.label ?: pinned[id]?.shortLabel)?.toString().orEmpty()

    /** False once the app is gone from the phone, not while it is only being updated or switched off. */
    fun installed(id: String): Boolean =
        id in all ||
            lockedAway(id) ||
            try {
                activity.packageManager.getPackageInfo(
                    packageOf(id),
                    PackageManager.MATCH_DISABLED_COMPONENTS,
                )
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }

    /** A locked profile lists nothing, and what stood on a page from it must stay there. */
    private fun lockedAway(id: String): Boolean {
        val serial = id.substringAfter('#', "").toLongOrNull() ?: return false
        val profile = users.getUserForSerialNumber(serial) ?: return false
        return all.values.none { it.user == profile }
    }

    fun open(id: String) {
        val shortcut =
            pinned[id] ?: return act(id) { launcher.startMainActivity(it.componentName, it.user, null, null) }
        try {
            launcher.startShortcut(shortcut, null, null)
        } catch (_: ActivityNotFoundException) {
            refused()
        } catch (_: IllegalStateException) {
            refused()
        } catch (_: SecurityException) {
            refused()
        }
    }

    fun details(id: String) = act(id) { launcher.startAppDetailsActivity(it.componentName, it.user, null, null) }

    /** An app can be removed or updating between the list and the tap. */
    private fun act(
        id: String,
        start: (LauncherActivityInfo) -> Unit,
    ) {
        try {
            all[id]?.let(start)
        } catch (_: ActivityNotFoundException) {
            refused()
        } catch (_: SecurityException) {
            refused()
        }
    }

    private fun refused() = Toast.makeText(activity, R.string.app_refused, Toast.LENGTH_LONG).show()

    companion object {
        private const val SHORTCUT = "shortcut:"

        /** A pinned shortcut stands among the apps of a page under this name. */
        fun shortcutId(shortcut: ShortcutInfo) = "$SHORTCUT${shortcut.`package`}/${shortcut.id}"

        fun packageOf(id: String) = id.removePrefix(SHORTCUT).substringBefore('/')

        private const val SHORTCUTS = 4
    }
}
