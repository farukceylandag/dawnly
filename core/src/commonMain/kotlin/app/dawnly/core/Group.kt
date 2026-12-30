package app.dawnly.core

/** Card groups, declared in the order they are shown. */
enum class Group {
    LIVE,
    MESSAGES,
    MAIL,
    CALENDAR,
    MONEY,
    SHOPPING,
    DEVELOPER,
    SOCIAL,
    OTHER,
}

/** What the sorter needs to know about a notification. No Android types, so it is tested on the computer. */
data class NotificationShape(
    val packageName: String,
    /** `Notification.category`, or null. */
    val category: String? = null,
    /** Simple name of the notification template, for example `MessagingStyle`. */
    val style: String = "",
    val isOngoing: Boolean = false,
    val hasProgress: Boolean = false,
    val isGroupSummary: Boolean = false,
    /** `ApplicationInfo.category`. */
    val appCategory: Int = -1,
    /** An AI app: what it keeps pinned is work in progress, not a background helper. */
    val isAssistant: Boolean = false,
)
