package app.zapitch.domain

import app.zapitch.domain.playback.DisplayMode
import app.zapitch.domain.playback.DisplayModeChoice
import app.zapitch.domain.playback.FrameRateEstimate
import app.zapitch.domain.playback.StandardFrameRates
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FrameRateTest {
    private val ntsc = 1000f / 1001
    private val hd60 = DisplayMode(1, 1920, 1080, 60.000004f)
    private val hd50 = DisplayMode(2, 1920, 1080, 50f)
    private val hd5994 = DisplayMode(3, 1920, 1080, 59.94006f)
    private val hd24 = DisplayMode(4, 1920, 1080, 23.976f)
    private val hd25 = DisplayMode(5, 1920, 1080, 25f)
    private val uhd50 = DisplayMode(6, 3840, 2160, 50f)

    private fun measured(
        gapUs: (Int) -> Long,
        frames: Int = 48,
    ): Float? {
        val estimate = FrameRateEstimate(frames)
        var time = 1_000_000L
        return List(frames + 5) { i -> estimate.add(time).also { time += gapUs(i) } }.singleOrNull { it != null }
    }

    @Test
    fun onlyStandardRatesAreTrusted() {
        assertEquals(25f, StandardFrameRates.near(25.1f))
        assertEquals(30 * ntsc, StandardFrameRates.near(29.97f))
        assertEquals(30f, StandardFrameRates.near(30f))
        assertNull(StandardFrameRates.near(-1f))
        assertNull(StandardFrameRates.near(Float.NaN))
        assertNull(StandardFrameRates.near(37f))
    }

    @Test
    fun measuresFromFrameTimesDespiteJitterAndJumps() {
        assertEquals(50f, measured({ 20_000 }))
        assertEquals(25f, measured({ if (it % 7 == 0) 41_000 else 40_000 }))
        // Times in microseconds round 1001/30000 s to 33366 or 33367.
        assertEquals(30 * ntsc, measured({ if (it % 3 == 0) 33_367 else 33_366 }))
        assertEquals(60 * ntsc, measured({ if (it == 10) 5_000_000 else 16_683 }))
    }

    @Test
    fun answersOnceAndAgainAfterAReset() {
        val estimate = FrameRateEstimate(4)
        val first = List(8) { estimate.add(it * 40_000L) }
        assertEquals(listOf(null, null, null, null, 25f, null, null, null), first)
        estimate.reset()
        val second = List(6) { estimate.add(it * 20_000L) }
        assertEquals(50f, second.filterNotNull().single())
    }

    @Test
    fun switchesToAMultipleOfTheFrameRateAtTheSameSize() {
        val modes = listOf(hd60, hd50, hd5994, hd24, hd25, uhd50)
        assertEquals(hd50, DisplayModeChoice.forFrameRate(modes, hd60, 25f))
        assertEquals(hd50, DisplayModeChoice.forFrameRate(modes, hd60, 50f))
        assertEquals(hd24, DisplayModeChoice.forFrameRate(modes, hd60, 24 * ntsc))
        assertEquals(hd5994, DisplayModeChoice.forFrameRate(modes, hd50, 60 * ntsc))
        assertEquals(hd60, DisplayModeChoice.forFrameRate(modes, hd50, 30f))
    }

    @Test
    fun staysWhenTheCurrentModeAlreadyFitsOrNothingDoes() {
        assertNull(DisplayModeChoice.forFrameRate(listOf(hd60, hd50), hd60, 30f))
        assertNull(DisplayModeChoice.forFrameRate(listOf(hd60, hd50), hd50, 25f))
        assertNull(DisplayModeChoice.forFrameRate(listOf(hd60, hd50), hd60, 24 * ntsc))
        assertNull(DisplayModeChoice.forFrameRate(listOf(hd60, uhd50), hd60, 50f))
    }

    @Test
    fun aCloseRateIsUsedWhenNoExactOneExists() {
        assertEquals(hd60, DisplayModeChoice.forFrameRate(listOf(hd60, hd50), hd50, 60 * ntsc))
        assertNull(DisplayModeChoice.forFrameRate(listOf(hd60, hd5994), hd5994, 60 * ntsc))
    }
}
