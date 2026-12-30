package app.dawnly.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ShelvesTest {
    private val shelves = Shelves()

    @Test
    fun `a listed app wins over what it says about itself`() {
        assertEquals(Shelf.MEDIA, shelves.of("com.google.android.youtube", appCategory = 4))
    }

    @Test
    fun `the notification catalogue puts banks and shops on their tabs`() {
        assertEquals(Shelf.MONEY, shelves.of("com.teb", appCategory = -1))
        assertEquals(Shelf.SHOPPING, shelves.of("com.getir", appCategory = 7))
        assertEquals(Shelf.WORK, shelves.of("com.github.android", appCategory = -1))
    }

    @Test
    fun `unknown apps go by their Android category, else to tools`() {
        assertEquals(Shelf.GAMES, shelves.of("any.game", appCategory = 0))
        assertEquals(Shelf.TRAVEL, shelves.of("any.map", appCategory = 6))
        assertEquals(Shelf.TOOLS, shelves.of("any.app", appCategory = -1))
    }

    @Test
    fun `every table line names a shelf`() {
        assertEquals(Shelf.SOCIAL, Shelves.parse("# note\n\n social  a.b")["a.b"])
        Shelves()
    }
}
