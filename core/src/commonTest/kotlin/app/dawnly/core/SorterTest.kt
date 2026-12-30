package app.dawnly.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SorterTest {
    @Test
    fun aBankMessageStaysMoney() {
        val sorter = Sorter(AppCatalog.parse("money com.bank"))
        assertEquals(Group.MONEY, sorter.sort(NotificationShape("com.bank", category = "msg")))
    }

    private val sorter = Sorter(AppCatalog.bundled())

    @Test
    fun `noise never becomes a card`() {
        assertNull(sorter.sort(NotificationShape("com.whatsapp", "msg", "MessagingStyle", isGroupSummary = true)))
        assertNull(sorter.sort(NotificationShape("any.player", "transport", "MediaStyle", isOngoing = true)))
        assertNull(sorter.sort(NotificationShape("com.xiaomi.aicr", isOngoing = true)))
        assertNull(sorter.sort(NotificationShape("com.android.mtp", "sys")))
    }

    @Test
    fun `progress and calls are live`() {
        assertEquals(Group.LIVE, sorter.sort(NotificationShape("any.app", isOngoing = true, hasProgress = true)))
        assertEquals(Group.LIVE, sorter.sort(NotificationShape("com.whatsapp", "call", "CallStyle", isOngoing = true)))
    }

    @Test
    fun `what an AI app keeps pinned is work in progress`() {
        val working = NotificationShape("com.anthropic.claude", isOngoing = true, isAssistant = true)

        assertEquals(Group.LIVE, sorter.sort(working))
    }

    @Test
    fun `a direct message and a like from one app part ways`() {
        val message = NotificationShape("com.instagram.android", style = "MessagingStyle", appCategory = 4)
        val like = NotificationShape("com.instagram.android", appCategory = 4)

        assertEquals(Group.MESSAGES, sorter.sort(message))
        assertEquals(Group.SOCIAL, sorter.sort(like))
    }

    @Test
    fun `category wins over the catalog`() {
        assertEquals(Group.MAIL, sorter.sort(NotificationShape("com.google.android.gm", "email")))
        assertEquals(Group.CALENDAR, sorter.sort(NotificationShape("com.google.android.calendar", "event")))
    }

    @Test
    fun `catalog covers banks, shops and developer tools`() {
        assertEquals(Group.MONEY, sorter.sort(NotificationShape("com.garanti.cepsubesi")))
        assertEquals(Group.SHOPPING, sorter.sort(NotificationShape("trendyol.com", "promo")))
        assertEquals(Group.DEVELOPER, sorter.sort(NotificationShape("com.github.android")))
    }

    @Test
    fun `an unknown app is never lost`() {
        assertEquals(Group.OTHER, sorter.sort(NotificationShape("a.b.c")))
        assertEquals(Group.SOCIAL, sorter.sort(NotificationShape("a.b.c", appCategory = 4)))
    }
}
