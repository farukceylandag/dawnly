package app.dawnly.core

/** The tabs of the app list. */
enum class Shelf {
    SOCIAL,
    WORK,
    MONEY,
    SHOPPING,
    FOOD,
    TRAVEL,
    MEDIA,
    GAMES,
    TOOLS,
}

/**
 * Puts an app on a tab. Known apps come from the tables, the rest from what the app says about itself
 * (Android's category number). A shelf the user picked is applied by the caller and wins over this.
 */
class Shelves(
    private val listed: Map<String, Shelf> = bundled(),
    private val catalog: AppCatalog = AppCatalog.bundled(),
) {
    fun of(
        packageName: String,
        appCategory: Int,
    ): Shelf = listed[packageName] ?: byGroup(catalog.groupOf(packageName)) ?: byCategory(appCategory)

    private fun byGroup(group: Group?) =
        when (group) {
            Group.MONEY -> Shelf.MONEY
            Group.SHOPPING -> Shelf.SHOPPING
            Group.MAIL, Group.CALENDAR, Group.DEVELOPER -> Shelf.WORK
            Group.MESSAGES, Group.SOCIAL -> Shelf.SOCIAL
            else -> null
        }

    /** The values of `ApplicationInfo.CATEGORY_*`. */
    private fun byCategory(appCategory: Int) =
        when (appCategory) {
            0 -> Shelf.GAMES
            1, 2, 3, 5 -> Shelf.MEDIA
            4 -> Shelf.SOCIAL
            6 -> Shelf.TRAVEL
            7 -> Shelf.WORK
            else -> Shelf.TOOLS
        }

    companion object {
        fun parse(table: String): Map<String, Shelf> =
            entries(table).associate { (shelf, packageName) -> packageName to Shelf.valueOf(shelf.uppercase()) }

        private fun bundled() = parse(DEFAULT_SHELVES)
    }
}
