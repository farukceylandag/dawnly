package app.dawnly.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DictationTest {
    @Test
    fun turnsAreJoinedAndSpeechResetsTheSilence() {
        val dictation = Dictation()
        assertTrue(dictation.take("hello"))
        assertTrue(dictation.take(""))
        assertTrue(dictation.take(""))
        assertTrue(dictation.take("there"))
        assertEquals("hello there", dictation.said)
        assertEquals("hello there again", dictation.with("again"))
    }

    @Test
    fun longSilenceEndsIt() {
        val dictation = Dictation()
        repeat(2) { assertTrue(dictation.take("")) }
        assertFalse(dictation.take(""))
    }
}
