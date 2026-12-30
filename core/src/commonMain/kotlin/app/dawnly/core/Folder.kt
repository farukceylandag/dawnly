package app.dawnly.core

/** Apps kept together on one tab. An app is in one folder at most, so any member names its folder. */
data class Folder(
    val shelf: Shelf,
    val name: String,
    val apps: List<String>,
)

fun List<Folder>.holding(app: String): Folder? = find { app in it.apps }

/** [app] dropped on [target]: into the folder of the target, or into a new one with it. */
fun List<Folder>.join(
    app: String,
    target: String,
    shelf: Shelf,
): List<Folder> {
    if (app == target || holding(target)?.apps?.contains(app) == true) return this
    val rest = leave(app)
    val folder = rest.holding(target) ?: return rest + Folder(shelf, "", listOf(target, app))
    return rest.map { if (it == folder) it.copy(apps = it.apps + app) else it }
}

/** A folder with one app left is no folder. */
fun List<Folder>.leave(app: String): List<Folder> = map { it.copy(apps = it.apps - app) }.filter { it.apps.size > 1 }

fun List<Folder>.rename(
    member: String,
    name: String,
): List<Folder> = map { if (member in it.apps) it.copy(name = name) else it }

fun List<Folder>.ungroup(member: String): List<Folder> = filterNot { member in it.apps }

/**
 * What a tab shows: its folders with the members that are there now, then the rest. An app that is
 * hidden or updating is left out of a folder without being forgotten.
 */
fun List<Folder>.arrange(
    shelf: Shelf,
    present: List<String>,
): Pair<List<Folder>, List<String>> {
    val folders =
        filter { it.shelf == shelf }
            .map { folder -> folder.copy(apps = folder.apps.filter { it in present }) }
            .filter { it.apps.size > 1 }
    val grouped = folders.flatMap { it.apps }.toSet()
    return folders to present.filterNot { it in grouped }
}
