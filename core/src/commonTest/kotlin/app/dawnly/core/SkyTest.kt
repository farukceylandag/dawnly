package app.dawnly.core

import kotlin.test.Test
import kotlin.test.assertEquals

class SkyTest {
    @Test
    fun codesBecomeTheNearestWord() {
        assertEquals(Sky.CLEAR, Sky.of(1))
        assertEquals(Sky.CLOUDY, Sky.of(3))
        assertEquals(Sky.FOG, Sky.of(48))
        assertEquals(Sky.RAIN, Sky.of(81))
        assertEquals(Sky.SNOW, Sky.of(86))
        assertEquals(Sky.STORM, Sky.of(95))
    }
}
