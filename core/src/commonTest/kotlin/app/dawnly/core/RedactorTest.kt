package app.dawnly.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RedactorTest {
    @Test
    fun masksGroupedCodes() {
        assertEquals("Code ••••", Redactor.hideCodes("Code 123-456"))
        assertEquals("Code ••••", Redactor.hideCodes("Code 123 456"))
    }

    @Test
    fun keepsMoneyForTheTapToShow() {
        assertEquals("Paid 1500 TL", Redactor.hideCodes("Paid 1500 TL"))
        assertEquals("Paid $2500", Redactor.hideCodes("Paid $2500"))
    }

    @Test
    fun masksCodesThatSitBesideAnotherSum() {
        assertEquals("Code •••• TL 1.250,00", Redactor.hideCodes("Code 482913 TL 1.250,00"))
        assertEquals("500 TL •••• is your code", Redactor.hideCodes("500 TL 482913 is your code"))
        assertEquals("1500 ₽", Redactor.hideCodes("1500 ₽"))
    }

    @Test
    fun findsSumsOfMoney() {
        assertTrue(Redactor.hasAmount("₺250 spent"))
        assertTrue(Redactor.hasAmount("1.250,00 TL"))
        assertFalse(Redactor.hasAmount("Meet at 5"))
    }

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
