package app.zapitch.presentation

import app.zapitch.presentation.player.ChannelNumber
import kotlin.test.Test
import kotlin.test.assertEquals

class ChannelNumberTest {
    private fun typed(vararg digits: Int) = digits.fold("") { typed, digit -> ChannelNumber.type(typed, digit) }

    @Test
    fun digitsMakeANumberWithoutLeadingZeros() {
        assertEquals("12", typed(1, 2))
        assertEquals("7", typed(0, 0, 7))
        assertEquals("", typed(0))
    }

    @Test
    fun aFourthDigitStartsOverFromTheNewest() {
        assertEquals("234", typed(1, 2, 3, 4))
    }

    @Test
    fun itTunesAtOnceWhenNoLongerNumberCouldMatch() {
        // With 12 favorites, 1 could become 10, 11 or 12; 2 can't become anything.
        assertEquals(false, ChannelNumber.complete("1", 12))
        assertEquals(true, ChannelNumber.complete("2", 12))
        assertEquals(true, ChannelNumber.complete("12", 12))
        assertEquals(true, ChannelNumber.complete("5", 9))
        assertEquals(true, ChannelNumber.complete("100", 999))
        assertEquals(false, ChannelNumber.complete("", 12))
    }
}
