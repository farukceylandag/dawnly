package app.dawnly.core

import kotlin.test.Test
import kotlin.test.assertEquals

class RedactorTest {
    @Test
    fun `one-time codes are hidden`() {
        assertEquals("Kodunuz •••• paylasmayin", Redactor.hideCodes("Kodunuz 482913 paylasmayin"))
        assertEquals("code ••••.", Redactor.hideCodes("code 4821."))
    }

    @Test
    fun `amounts and long tracking numbers stay`() {
        assertEquals("1.250,00 TL", Redactor.hideCodes("1.250,00 TL"))
        assertEquals("Takip 123456789012", Redactor.hideCodes("Takip 123456789012"))
    }

    @Test
    fun `money masks every digit`() {
        assertEquals("•.•••,•• TL", Redactor.hideAmounts("1.250,00 TL"))
    }
}
