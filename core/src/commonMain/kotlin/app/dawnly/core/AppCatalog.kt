package app.dawnly.core

/**
 * Package name to group, for what Android cannot tell us (it has no "bank" or "shop" app type).
 * The data lives in `DefaultApps.kt`.
 */
class AppCatalog(
    private val groups: Map<String, Group>,
) {
    fun groupOf(packageName: String): Group? = groups[packageName]

    companion object {
        fun parse(tsv: String): AppCatalog =
            AppCatalog(
                tsv
                    .lineSequence()
                    .map(String::trim)
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .map { it.split(Regex("\\s+")) }
                    .associate { (group, packageName) -> packageName to Group.valueOf(group.uppercase()) },
            )

        fun bundled(): AppCatalog = parse(DEFAULT_APPS)
    }
}
