package app.zapitch.presentation

import app.zapitch.domain.model.Reminder
import app.zapitch.presentation.reminder.ReminderViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class ReminderTest : ViewModelTest() {
    private val world = FakeWorld()
    private val minute = 60_000L

    private fun at(
        title: String,
        inMinutes: Int,
        lasting: Int = 30,
    ): Reminder {
        val start = world.now + inMinutes * minute
        return Reminder(testKey(1), "Channel 1", title, start, start + lasting * minute)
    }

    private fun TestScope.reminders(): ReminderViewModel =
        ReminderViewModel(world.reminders, world.clock).also {
            backgroundScope.launch { it.due.collect {} }
            runCurrent()
        }

    /** The clock the reminders read, moved on with the scheduler's. */
    private fun TestScope.wait(minutes: Int) = waitMillis(minutes * minute)

    private fun TestScope.waitMillis(millis: Long) {
        world.now += millis
        advanceTimeBy(millis)
        runCurrent()
    }

    @Test
    fun aReminderShowsShortlyBeforeItsProgrammeAndUntilItIsAnswered() =
        test {
            world.reminders.add(at("Match", inMinutes = 10))
            val viewModel = reminders()
            assertNull(viewModel.due.value)
            wait(8)
            assertEquals("Match", viewModel.due.value?.title)
            wait(5)
            // Still there once it has started.
            assertEquals("Match", viewModel.due.value?.title)
            viewModel.answer(checkNotNull(viewModel.due.value))
            runCurrent()
            assertNull(viewModel.due.value)
            assertEquals(emptyList(), world.reminders.all.value)
        }

    @Test
    fun oneThatCameDueWhileClosedShowsOnOpeningIfStillOnAndEndedOnesAreForgotten() =
        test {
            world.reminders.add(at("Over", inMinutes = -60))
            world.reminders.add(at("On", inMinutes = -10))
            val viewModel = reminders()
            assertEquals("On", viewModel.due.value?.title)
            assertEquals(
                listOf("On"),
                world.reminders.all.value
                    .map { it.title },
            )
        }

    @Test
    fun itShowsAtItsTimeAndNotAtTheNextMinute() =
        test {
            val reminder = at("Match", inMinutes = 10)
            world.reminders.add(reminder.copy(startMillis = reminder.startMillis + 30_000))
            val viewModel = reminders()
            waitMillis(8 * minute + 29_000)
            assertNull(viewModel.due.value)
            waitMillis(1_000)
            assertEquals("Match", viewModel.due.value?.title)
        }

    @Test
    fun itGoesAwayWhenItsProgrammeEnds() =
        test {
            world.reminders.add(at("Short", inMinutes = 1, lasting = 5))
            val viewModel = reminders()
            assertEquals("Short", viewModel.due.value?.title)
            wait(7)
            assertNull(viewModel.due.value)
        }
}
