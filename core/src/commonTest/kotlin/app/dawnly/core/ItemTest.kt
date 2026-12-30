package app.dawnly.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ItemTest {
    private fun app(
        name: String,
        x: Int,
        y: Int = 0,
        page: Int = 0,
    ) = Item(page, x, y, listOf(name))

    private val two = listOf(app("a", 0), app("b", 1))

    @Test
    fun placingTakesTheFirstFreeCellAndOpensAPageWhenFull() {
        assertEquals(app("c", 2), two.place(app("c", 0)).last())
        val full = (0 until Grid.ROWS * Grid.columns).fold(emptyList<Item>()) { all, i -> all.place(app("$i", 0)) }
        assertEquals(app("z", 0, page = 1), full.place(app("z", 0)).last())
    }

    @Test
    fun aWideItemSkipsCellsItDoesNotFit() {
        val widget = Item(0, 0, 0, widget = 7, width = 4, height = 2)
        assertEquals(1, two.place(widget).last().y)
        assertEquals(widget.copy(width = 4), emptyList<Item>().place(widget.copy(width = 9)).single())
    }

    @Test
    fun droppingOnAFreeCellMovesAndOnAnAppMakesAFolder() {
        assertEquals(setOf(app("a", 3, 2), app("b", 1)), two.drop(two[0], 0, 3, 2).toSet())
        assertEquals(listOf(Item(0, 1, 0, listOf("b", "a"))), two.drop(two[0], 0, 1, 0))
        assertEquals(two.toSet(), two.drop(two[0], 0, 0, 0).toSet())
    }

    @Test
    fun widgetsNeverJoinAndNeverLeaveTheGrid() {
        val widget = Item(0, 0, 1, widget = 7, width = 4, height = 2)
        val all = two + widget
        assertEquals(all, all.drop(two[0], 0, 2, 1))
        assertEquals(all, all.drop(widget, 0, 1, 1))
    }

    @Test
    fun removingAndTakingApartLoseNothingElse() {
        val folder = Item(0, 0, 0, listOf("a", "b", "c"), "Mine")
        val other = Item(0, 1, 0, listOf("b"))
        assertEquals(listOf(folder.copy(apps = listOf("a", "c")), other), listOf(folder, other).takeFrom(folder, "b"))
        val pair = Item(0, 0, 0, listOf("a", "b"), "Mine")
        assertEquals(listOf(app("a", 0)), listOf(pair).takeFrom(pair, "b"))
        assertEquals(emptyList(), listOf(app("a", 0)).takeFrom(app("a", 0), "a"))
        assertEquals(listOf(app("a", 0), app("b", 1), app("c", 2)), listOf(folder).spread(folder))
    }

    @Test
    fun aWideWidgetMovesByTheCellItIsHeldBy() {
        val widget = Item(0, 0, 0, widget = 7, width = 4, height = 2)
        val held = widget.grabbedAt(2, 1)
        assertEquals(2 to 1, held)
        assertEquals(0 to 2, widget.corner(3, 3, held))
        assertEquals(0 to Grid.ROWS - 2, widget.corner(2, Grid.ROWS - 1, 0 to 0))
    }

    @Test
    fun emptyPagesCloseUp() {
        assertEquals(
            listOf(app("a", 0, page = 0), app("b", 0, page = 1)),
            listOf(app("a", 0, page = 1), app("b", 0, page = 3)).compact(),
        )
    }

    @Test
    fun theFirstHomeHasFoldersFirstAndNoFolderOfOne() {
        val home = arrangeHome(listOf("One" to listOf("a"), "Two" to listOf("b", "c"), "None" to emptyList()))
        val last = Grid.ROWS - 1
        assertEquals(listOf(Item(0, 0, last, listOf("b", "c"), "Two"), app("a", 1, y = last)), home)
    }

    @Test
    fun aWidgetMovesWhatIsInItsWay() {
        val widget = Item(0, 0, 3, widget = 1, width = 2, height = 2)
        val moved = (two + widget).drop(widget, 0, 0, 0)
        assertEquals(widget.copy(y = 0), moved.at(0, 0, 0))
        assertEquals(listOf(2, 3), moved.filter { it.widget == null }.map { it.x }.sorted())
    }

    @Test
    fun pagesSitAgainstTheBottom() {
        assertEquals(List(2) { Grid.ROWS - 1 }, two.toBottom().map { it.y })
    }

    @Test
    fun aWidgetMadeLargerStaysOnThePageAndPushesApps() {
        val widget = Item(0, 2, 0, widget = 1, width = 2, height = 1)
        val grown = (two + widget).resize(widget, 4, 2)
        assertEquals(widget.copy(x = 0, width = 4, height = 2), grown.first { it.widget == 1 })
        assertEquals(listOf(2, 2), grown.filter { it.widget == null }.map { it.y })
    }

    @Test
    fun aNarrowerGridPlacesAgainWhatFellOff() {
        val items = listOf(app("a", 0), app("b", Grid.columns))
        assertEquals(listOf(0, 1), items.refit().map { it.x })
    }
}
