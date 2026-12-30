package app.dawnly.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChatLinkTest {
    @Test
    fun findsTheLinkAmongOtherWords() {
        val found = ChatLink.find("look at this\nhttps://claude.ai/share/abc-1 nice")
        assertEquals(ChatLink("com.anthropic.claude", "https://claude.ai/share/abc-1"), found)
    }

    @Test
    fun punctuationAroundTheLinkIsLeftOut() {
        val found = ChatLink.find("see [here](https://chatgpt.com/share/x1).")
        assertEquals("https://chatgpt.com/share/x1", found?.url)
    }

    @Test
    fun otherLinksAreNotChats() {
        assertNull(ChatLink.find("https://claude.ai/share/ https://example.com/share/1 claude.ai/share/2"))
    }
}
