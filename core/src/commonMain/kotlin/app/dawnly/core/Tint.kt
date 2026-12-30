package app.dawnly.core

/** A colour light enough to carry dark ink: white is mixed into [argb] until it is. */
fun paleEnough(argb: Int): Int {
    var red = argb shr 16 and 0xFF
    var green = argb shr 8 and 0xFF
    var blue = argb and 0xFF
    while (0.299 * red + 0.587 * green + 0.114 * blue < LIGHT) {
        red += (255 - red + STEP - 1) / STEP
        green += (255 - green + STEP - 1) / STEP
        blue += (255 - blue + STEP - 1) / STEP
    }
    return (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
}

private const val LIGHT = 180
private const val STEP = 10
