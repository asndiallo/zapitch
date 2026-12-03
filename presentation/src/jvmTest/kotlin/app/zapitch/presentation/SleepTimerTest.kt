package app.zapitch.presentation

import app.zapitch.presentation.sleep.SleepChoice
import app.zapitch.presentation.sleep.SleepTimer
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SleepTimerTest {
    private val minute = 60_000L

    private fun TestScope.timer() = SleepTimer({ testScheduler.currentTime }, backgroundScope)

    @Test
    fun eachPressMovesToTheNextChoice() =
        runTest {
            val timer = timer()
            val seen =
                (1..7).map {
                    timer.next(playingEndsAtMillis = 45 * minute)
                    timer.state.value.choice
                }
            assertEquals(
                listOf(
                    SleepChoice.Minutes30,
                    SleepChoice.Minutes60,
                    SleepChoice.Minutes90,
                    SleepChoice.Minutes120,
                    SleepChoice.EndOfPlaying,
                    SleepChoice.Off,
                    SleepChoice.Minutes30,
                ),
                seen,
            )
        }

    @Test
    fun skipsTheEndOfWhatIsPlayingWhenItIsNotKnown() =
        runTest {
            val timer = timer()
            repeat(5) { timer.next(playingEndsAtMillis = null) }
            assertEquals(SleepChoice.Off, timer.state.value.choice)
            repeat(5) { timer.next(playingEndsAtMillis = testScheduler.currentTime - 1) }
            assertEquals(SleepChoice.Off, timer.state.value.choice)
        }

    @Test
    fun warnsInTheLastMinuteThenStops() =
        runTest {
            val timer = timer()
            var expired = 0
            backgroundScope.launch { timer.expired.collect { expired++ } }
            timer.next(null)
            assertEquals(30 * minute, timer.state.value.endsAtMillis)
            advanceTimeBy(29 * minute - 1)
            runCurrent()
            assertFalse(timer.state.value.warning)
            advanceTimeBy(2)
            runCurrent()
            assertTrue(timer.state.value.warning)
            assertEquals(0, expired)
            advanceTimeBy(minute)
            runCurrent()
            assertEquals(1, expired)
            assertEquals(SleepChoice.Off, timer.state.value.choice)
            assertNull(timer.state.value.endsAtMillis)
        }

    @Test
    fun stopsAtTheEndOfWhatIsPlaying() =
        runTest {
            val timer = timer()
            var expired = 0
            backgroundScope.launch { timer.expired.collect { expired++ } }
            repeat(5) { timer.next(playingEndsAtMillis = 10 * minute) }
            assertEquals(SleepChoice.EndOfPlaying, timer.state.value.choice)
            advanceTimeBy(10 * minute + 1)
            runCurrent()
            assertEquals(1, expired)
        }

    @Test
    fun cancellingOrChangingStartsAfresh() =
        runTest {
            val timer = timer()
            var expired = 0
            backgroundScope.launch { timer.expired.collect { expired++ } }
            timer.next(null)
            advanceTimeBy(29 * minute + 1)
            runCurrent()
            assertTrue(timer.state.value.warning)
            timer.cancel()
            assertFalse(timer.state.value.warning)
            advanceTimeBy(5 * minute)
            runCurrent()
            assertEquals(0, expired)
            timer.next(null)
            timer.next(null)
            assertEquals(5 * minute + 29 * minute + 1 + 60 * minute, timer.state.value.endsAtMillis)
        }
}
