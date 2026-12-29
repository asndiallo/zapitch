package app.zapitch.presentation

import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.RemovedProfile
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.RemovedProfiles
import app.zapitch.presentation.profile.RemovedProfilesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RemovedProfilesTest {
    private val day = 86_400_000L

    private class Kept(
        vararg profiles: RemovedProfile,
    ) : RemovedProfiles {
        val all = MutableStateFlow(profiles.toList())
        val broughtBack = mutableListOf<SharedId>()

        override fun all() = all

        override suspend fun bringBack(id: SharedId): Boolean {
            delay(100)
            broughtBack += id
            all.value = all.value.filter { it.id != id }
            return true
        }

        override suspend fun forgetBefore(epochMillis: Long) = Unit
    }

    private fun removed(
        name: String,
        at: Long,
    ) = RemovedProfile(SharedId(name), name, ProfileColor.Sky, at)

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    @Test
    fun whatCanBeBroughtBackSaysForHowLongAndIsBroughtBackOnce() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val kept = Kept(removed("Me", 40 * day), removed("Old", 5 * day))
            val viewModel = RemovedProfilesViewModel(kept, Clock { 50 * day })
            advanceUntilIdle()
            // The other one ran out while the app stayed open.
            assertEquals(listOf("Me" to 20), viewModel.choices.value.map { it.name to it.daysLeft })
            viewModel.bringBack(SharedId("Me"))
            viewModel.bringBack(SharedId("Me"))
            advanceUntilIdle()
            assertEquals(listOf(SharedId("Me")), kept.broughtBack)
            assertEquals(emptyList(), viewModel.choices.value)
        }
}
