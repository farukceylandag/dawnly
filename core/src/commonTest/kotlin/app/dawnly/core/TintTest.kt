package app.dawnly.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TintTest {
    @Test
    fun aLightColourStaysAndADarkOneIsRaised() {
        val lime = 0xFFDCFF4F.toInt()
        assertEquals(lime, paleEnough(lime))
        val navy = paleEnough(0xFF10205A.toInt())
        assertTrue((navy shr 16 and 0xFF) > 150 && (navy and 0xFF) > (navy shr 16 and 0xFF))
    }
}
