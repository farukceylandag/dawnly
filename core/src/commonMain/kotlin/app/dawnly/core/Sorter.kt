package app.dawnly.core

/** Decides the group of a notification with ordered rules. There is no per-app code. */
class Sorter(
    private val catalog: AppCatalog,
) {
    /** Returns null for noise that never becomes a card. */
    fun sort(shape: NotificationShape): Group? =
        when {
            isNoise(shape) -> null

            isLive(shape) -> Group.LIVE

            shape.isOngoing && shape.isAssistant -> Group.LIVE

            // Background helpers pin an ongoing notification that is not worth a card.
            shape.isOngoing -> null

            // Bank alerts often look like messages; their amounts must still be hidden.
            catalog.groupOf(shape.packageName) == Group.MONEY -> Group.MONEY

            shape.style == "MessagingStyle" || shape.category == "msg" -> Group.MESSAGES

            else -> byCategory(shape.category) ?: catalog.groupOf(shape.packageName) ?: byAppType(shape)
        }

    private fun isNoise(shape: NotificationShape) =
        shape.isGroupSummary || shape.category in NOISE_CATEGORIES || shape.style in MEDIA_STYLES

    private fun isLive(shape: NotificationShape) =
        shape.hasProgress || shape.category in LIVE_CATEGORIES || shape.style in LIVE_STYLES

    private fun byCategory(category: String?) =
        when (category) {
            "email" -> Group.MAIL
            "event", "reminder", "alarm" -> Group.CALENDAR
            else -> null
        }

    private fun byAppType(shape: NotificationShape) =
        if (shape.category == "social" || shape.appCategory == APP_CATEGORY_SOCIAL) Group.SOCIAL else Group.OTHER

    private companion object {
        /** Same value as `ApplicationInfo.CATEGORY_SOCIAL`. */
        const val APP_CATEGORY_SOCIAL = 4
        val NOISE_CATEGORIES = setOf("transport", "service", "sys", "status")
        val MEDIA_STYLES = setOf("MediaStyle", "DecoratedMediaCustomViewStyle")
        val LIVE_CATEGORIES = setOf("call", "navigation", "progress", "stopwatch")
        val LIVE_STYLES = setOf("CallStyle", "ProgressStyle")
    }
}
