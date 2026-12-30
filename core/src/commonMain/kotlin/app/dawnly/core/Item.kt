package app.dawnly.core

/** Cells across and down on a home page. The owner may choose a column more. */
object Grid {
    var columns = 4
    const val ROWS = 7
}

/**
 * Something on a home page: one app, a folder of several, or a widget, on a grid of cells.
 * No two items overlap. An item is known by the cell of its top left corner.
 */
data class Item(
    val page: Int,
    val x: Int,
    val y: Int,
    val apps: List<String> = emptyList(),
    val name: String = "",
    val widget: Int? = null,
    val width: Int = 1,
    val height: Int = 1,
) {
    fun covers(
        onPage: Int,
        column: Int,
        row: Int,
    ) = page == onPage && column in x until x + width && row in y until y + height

    internal fun overlaps(other: Item) =
        page == other.page &&
            x < other.x + other.width &&
            other.x < x + width &&
            y < other.y + other.height &&
            other.y < y + height

    internal fun fits(others: List<Item>) =
        x >= 0 && y >= 0 && x + width <= Grid.columns && y + height <= Grid.ROWS && others.none(::overlaps)
}

fun List<Item>.at(
    page: Int,
    x: Int,
    y: Int,
): Item? = find { it.covers(page, x, y) }

/** [item] on the first free cell from [page] on; a new page when none has room. */
fun List<Item>.place(
    item: Item,
    page: Int = 0,
): List<Item> {
    val width = item.width.coerceIn(1, Grid.columns)
    val height = item.height.coerceIn(1, Grid.ROWS)
    val free =
        generateSequence(page) { it + 1 }
            .flatMap { onPage ->
                (0 until Grid.ROWS * Grid.columns).asSequence().map {
                    item.copy(
                        page = onPage,
                        x = it % Grid.columns,
                        y = it / Grid.columns,
                        width = width,
                        height = height,
                    )
                }
            }.first { it.fits(this) }
    return this + free
}

/**
 * [item] let go over a cell. It moves there if it has room; an app or folder let go over an app
 * or folder joins it; a widget makes what is in its way move aside. Anything else leaves everything
 * where it was.
 */
fun List<Item>.drop(
    item: Item,
    page: Int,
    x: Int,
    y: Int,
): List<Item> {
    val rest = this - item
    val moved = item.copy(page = page, x = x, y = y)
    if (moved.fits(rest)) return rest + moved
    if (item.widget != null) return if (moved.fits(emptyList())) rest.makeRoomFor(moved) else this
    val target = rest.at(page, x, y) ?: return this
    if (target.widget != null) return this
    return rest.map { if (it == target) it.copy(apps = (it.apps + item.apps).distinct()) else it }
}

/** [widget] made this wide and high, moved in from an edge it would cross; what is in the way moves aside. */
fun List<Item>.resize(
    widget: Item,
    width: Int,
    height: Int,
): List<Item> {
    val wide = width.coerceIn(1, Grid.columns)
    val high = height.coerceIn(1, Grid.ROWS)
    val x = minOf(widget.x, Grid.columns - wide)
    val y = minOf(widget.y, Grid.ROWS - high)
    return (this - widget).makeRoomFor(widget.copy(x = x, y = y, width = wide, height = high))
}

private fun List<Item>.makeRoomFor(item: Item): List<Item> {
    val inTheWay = filter(item::overlaps)
    return inTheWay.fold(this - inTheWay.toSet() + item) { items, other -> items.place(other, item.page) }
}

/** [app] taken out of [folder] alone. One app left needs no folder name; none left, no folder. */
fun List<Item>.takeFrom(
    folder: Item,
    app: String,
): List<Item> =
    mapNotNull { item ->
        if (item != folder) return@mapNotNull item
        val left = item.apps - app
        item.copy(apps = left, name = if (left.size > 1) item.name else "").takeIf { left.isNotEmpty() }
    }

/** Which of its own cells a finger on this column and row holds. */
fun Item.grabbedAt(
    column: Int,
    row: Int,
): Pair<Int, Int> = (column - x).coerceIn(0, width - 1) to (row - y).coerceIn(0, height - 1)

/** The top left cell of this item carried by [grabbed] to a column and row, kept on the page. */
fun Item.corner(
    column: Int,
    row: Int,
    grabbed: Pair<Int, Int>,
): Pair<Int, Int> =
    (column - grabbed.first).coerceIn(0, Grid.columns - width) to
        (row - grabbed.second).coerceIn(0, Grid.ROWS - height)

/** A folder taken apart: its apps go to free cells from its page on. */
fun List<Item>.spread(folder: Item): List<Item> {
    val first = (this - folder) + folder.copy(apps = folder.apps.take(1), name = "")
    return folder.apps.drop(1).fold(first) { items, app -> items.place(Item(0, 0, 0, listOf(app)), folder.page) }
}

/** Every page's block moved down to the bottom edge, within a thumb's reach. */
fun List<Item>.toBottom(): List<Item> {
    val below = groupBy { it.page }.mapValues { page -> Grid.ROWS - page.value.maxOf { it.y + it.height } }
    return map { it.copy(y = it.y + maxOf(below.getValue(it.page), 0)) }
}

/** After a change of grid: what no longer fits on its page is placed again, the rest stays put. */
fun List<Item>.refit(): List<Item> {
    val (inside, outside) = partition { it.x + it.width <= Grid.columns }
    return outside.fold(inside) { items, item -> items.place(item, item.page) }
}

/** Empty pages close up, so that the ones left are numbered from 0 without gaps. */
fun List<Item>.compact(): List<Item> {
    val used = map { it.page }.distinct().sorted()
    return map { it.copy(page = used.indexOf(it.page)) }
}

/**
 * The first home pages: a folder for each group of two or more apps, then the single ones.
 * Every group is a name with its apps, in the order they should be read.
 */
fun arrangeHome(groups: List<Pair<String, List<String>>>): List<Item> {
    val (folders, singles) = groups.filter { it.second.isNotEmpty() }.partition { it.second.size > 1 }
    return (folders + singles)
        .fold(emptyList<Item>()) { items, (name, apps) ->
            items.place(Item(0, 0, 0, apps, if (apps.size > 1) name else ""))
        }.toBottom()
}
