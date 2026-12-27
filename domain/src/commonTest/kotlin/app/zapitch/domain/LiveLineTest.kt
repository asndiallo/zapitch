package app.zapitch.domain

import app.zapitch.domain.playback.KeptLive
import app.zapitch.domain.playback.LiveLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LiveLineTest {
    private val minute = 60_000L
    private val ten = 600 * minute

    @Test
    fun skippingStaysWithinWhatsKept() {
        val kept = KeptLive(oldestMillis = 20_000, positionMillis = 45_000, newestMillis = 60_000)
        assertEquals(35_000, kept.skip(45_000, repeats = 0, forward = false))
        assertEquals(20_000, kept.skip(25_000, repeats = 0, forward = false))
        assertEquals(60_000, kept.skip(55_000, repeats = 0, forward = true))
        assertEquals(20_000, kept.skip(45_000, repeats = 5, forward = false), "held, it goes faster")
        assertEquals(15_000, kept.behindMillis)
    }

    @Test
    fun aProgrammesLineShowsWhatsKeptWatchedAndLive() {
        // Twenty minutes in, ten of them kept, watching five minutes behind.
        val kept = KeptLive(0, 5 * minute, 10 * minute)
        val line = LiveLine.of(ten, ten + 40 * minute, ten + 20 * minute, kept)
        assertEquals(LiveLine(ten, ten + 40 * minute, from = 0.25f, position = 0.375f, live = 0.5f), line)
    }

    @Test
    fun withNothingKeptTheLineIsTheProgrammesProgress() {
        val line = LiveLine.of(ten, ten + 40 * minute, ten + 10 * minute, kept = null)
        assertEquals(LiveLine(ten, ten + 40 * minute, from = 0f, position = 0.25f, live = 0.25f), line)
    }

    @Test
    fun whatsWatchedFromBeforeTheProgrammeIsOnTheLine() {
        val kept = KeptLive(0, 0, 30 * minute)
        val line = LiveLine.of(ten, ten + 30 * minute, ten + 10 * minute, kept)
        assertEquals(LiveLine(ten - 20 * minute, ten + 30 * minute, from = 0f, position = 0f, live = 0.6f), line)
    }

    @Test
    fun withoutAProgrammeTheLineIsWhatsKept() {
        val kept = KeptLive(0, 5 * minute, 10 * minute)
        assertEquals(
            LiveLine(ten - 10 * minute, ten, from = 0f, position = 0.5f, live = 1f),
            LiveLine.of(null, null, ten, kept),
        )
        assertNull(LiveLine.of(null, null, ten, kept = null))
        assertNull(LiveLine.of(null, null, ten, KeptLive(0, 0, 0)), "nothing to show yet")
    }

    @Test
    fun aProgrammeThatRunsOverEndsAtWhatsLive() {
        val line = LiveLine.of(ten, ten + 10 * minute, ten + 20 * minute, kept = null)
        assertEquals(1f, line?.live)
        assertEquals(ten + 20 * minute, line?.endMillis)
    }
}
