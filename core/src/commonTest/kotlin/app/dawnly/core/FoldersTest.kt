package app.dawnly.core

import kotlin.test.Test
import kotlin.test.assertEquals

class FoldersTest {
    private val pair = emptyList<Folder>().join("b", "a", Shelf.TOOLS)

    @Test
    fun droppingOnAnAppMakesAFolderAndOnAFolderGrowsIt() {
        assertEquals(listOf("a", "b"), pair.single().apps)
        assertEquals(listOf("a", "b", "c"), pair.join("c", "b", Shelf.TOOLS).single().apps)
        assertEquals(pair, pair.join("a", "b", Shelf.TOOLS))
        assertEquals(pair, pair.join("a", "a", Shelf.TOOLS))
    }

    @Test
    fun anAppMovesFromOneFolderToAnother() {
        val two = pair.join("d", "c", Shelf.TOOLS).join("e", "c", Shelf.TOOLS)
        val moved = two.join("d", "a", Shelf.TOOLS)
        assertEquals(listOf(listOf("a", "b", "d"), listOf("c", "e")), moved.map { it.apps })
    }

    @Test
    fun aFolderWithOneAppLeftIsGone() {
        assertEquals(emptyList(), pair.leave("a"))
        assertEquals(emptyList(), pair.ungroup("b"))
    }

    @Test
    fun aTabShowsFoldersThenTheRestAndForgetsNothing() {
        val (folders, loose) = pair.rename("a", "Mine").arrange(Shelf.TOOLS, listOf("a", "b", "c"))
        assertEquals("Mine", folders.single().name)
        assertEquals(listOf("c"), loose)
        assertEquals(emptyList<Folder>() to listOf("a", "c"), pair.arrange(Shelf.TOOLS, listOf("a", "c")))
        assertEquals(emptyList(), pair.arrange(Shelf.GAMES, listOf("a", "b")).first)
    }
}
