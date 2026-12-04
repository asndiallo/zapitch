package app.zapitch.domain

import app.zapitch.domain.timeshift.TimeShiftWindow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TimeShiftWindowTest {
    /** Writes [sequence]: two seconds and 100 bytes, after those before it. */
    private fun TimeShiftWindow.segment(
        sequence: Long,
        maxBytes: Long = Long.MAX_VALUE,
    ): List<Long> {
        open(sequence, startMicros = sequence * 2_000_000, offset = sequence * 100)
        return close(2_000, 100, maxBytes).map { it.sequence }
    }

    @Test
    fun theOldestGoWhenTheWindowIsFullInTimeOrInSpace() {
        val window = TimeShiftWindow(maxMillis = 6_000)
        (0L..2).forEach { assertEquals(emptyList(), window.segment(it)) }
        assertEquals(listOf(0L), window.segment(3))
        assertEquals(6_000, window.durationMillis)
        assertEquals(listOf(1L), window.trim(maxBytes = 200).map { it.sequence })
        assertEquals(200, window.bytes)
        assertEquals(2L, window.oldest()?.sequence)
    }

    @Test
    fun theNewestStaysWhateverTheSpace() {
        val window = TimeShiftWindow(maxMillis = 1_800_000)
        window.segment(0)
        assertEquals(listOf(0L), window.segment(1, maxBytes = 10))
        assertEquals(emptyList(), window.trim(maxBytes = 0))
        assertEquals(2_000, window.durationMillis)
    }

    @Test
    fun aSeekPlaysFromTheSegmentThatHoldsItsTimeOrTheOldestKept() {
        val window = TimeShiftWindow(maxMillis = 1_800_000)
        assertNull(window.seekPoint(0))
        (0L until 900).forEach { window.segment(it) }
        window.open(900, startMicros = 1_800_000_000, offset = 90_000)
        assertEquals(450L, window.seekPoint(901_000_000)?.sequence)
        assertEquals(450L, window.seekPoint(900_000_000)?.sequence)
        assertEquals(900L, window.seekPoint(1_801_000_000)?.sequence)
        assertEquals(900L, window.newest()?.sequence)
        window.trim(maxBytes = 50_000)
        // What's gone plays from the oldest still kept.
        assertEquals(400L, window.seekPoint(0)?.sequence)
    }

    @Test
    fun eachByteIsFoundInItsSegmentWhileItsKept() {
        val window = TimeShiftWindow(maxMillis = 1_800_000)
        (0L until 5).forEach { window.segment(it) }
        window.open(5, startMicros = 10_000_000, offset = 500)
        assertEquals(0L, window.segmentAt(0)?.sequence)
        assertEquals(2L, window.segmentAt(299)?.sequence)
        assertEquals(3L, window.segmentAt(300)?.sequence)
        // The one being written holds everything from its start.
        assertEquals(5L, window.segmentAt(10_000)?.sequence)
        window.trim(maxBytes = 200)
        assertNull(window.segmentAt(250))
        assertEquals(3L, window.segmentAt(350)?.sequence)
    }
}
