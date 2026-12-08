package app.zapitch.domain

import app.zapitch.domain.playback.SeekSteps
import app.zapitch.domain.timeshift.RecordingRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecordingRulesTest {
    private val mb = 1024L * 1024

    private fun stream(vararg starts: Pair<Int, Int>) =
        ByteArray(RecordingRules.SNIFF_BYTES).also { bytes ->
            starts.forEach { (at, value) -> bytes[at] = value.toByte() }
        }

    @Test
    fun twoPacketsStartingWithASyncByteAreMpegTs() {
        val ts = stream(0 to 0x47, 188 to 0x47)
        assertTrue(RecordingRules.isMpegTs(ts, ts.size))
    }

    @Test
    fun aPageOrAPlaylistIsNot() {
        val playlist = "#EXTM3U\n".encodeToByteArray().copyOf(RecordingRules.SNIFF_BYTES)
        assertFalse(RecordingRules.isMpegTs(playlist, playlist.size))
        val oneSync = stream(0 to 0x47)
        assertFalse(RecordingRules.isMpegTs(oneSync, oneSync.size))
    }

    @Test
    fun aStreamThatEndsTooSoonToTellIsNot() {
        val ts = stream(0 to 0x47, 188 to 0x47)
        assertFalse(RecordingRules.isMpegTs(ts, 200))
    }

    @Test
    fun aSmallDiskKeepsHalfAGigabyteFree() {
        assertEquals(1_536 * mb, RecordingRules.usableBytes(2_048 * mb, 4_096 * mb, keptBytes = 0))
    }

    @Test
    fun aLargeDiskKeepsATenthFree() {
        assertEquals(10_000 * mb, RecordingRules.usableBytes(20_000 * mb, 100_000 * mb, keptBytes = 0))
    }

    @Test
    fun whatsKeptAlreadyCountsAsUsable() {
        assertEquals(1_600 * mb, RecordingRules.usableBytes(2_048 * mb, 4_096 * mb, keptBytes = 64 * mb))
    }

    @Test
    fun holdingAKeySeeksFasterAndStaysInsideTheFile() {
        assertEquals(40_000, SeekSteps.next(30_000, repeats = 0, forward = true, durationMillis = 100_000))
        assertEquals(60_000, SeekSteps.next(30_000, repeats = 5, forward = true, durationMillis = 100_000))
        assertEquals(100_000, SeekSteps.next(90_000, repeats = 30, forward = true, durationMillis = 100_000))
        assertEquals(0, SeekSteps.next(5_000, repeats = 0, forward = false, durationMillis = 100_000))
    }
}
