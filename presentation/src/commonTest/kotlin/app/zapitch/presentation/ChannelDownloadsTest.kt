package app.zapitch.presentation

import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.source.ChannelDownloads
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds

internal class ChannelDownloadsTest : ViewModelTest() {
    private val world = FakeWorld()
    private val both = setOf(SourceId(1), SourceId(2))

    private suspend fun TestScope.downloads(vararg refreshedAt: Long): ChannelDownloads {
        refreshedAt.forEach {
            val id = world.sources.create("S")
            world.vault.save(id, testAccount)
        }
        world.sources.all.value =
            world.sources.all.value
                .zip(refreshedAt.toList()) { source, at -> source.copy(refreshedAtEpochMillis = at) }
        return ChannelDownloads(world.refreshSources, backgroundScope)
    }

    @Test
    fun onlyWhatIsOldAndTheProfilesOwnIsDownloaded() =
        test {
            val downloads = downloads(0, world.now, 0)
            downloads.startIfDue(both)
            advanceUntilIdle()
            runCurrent()
            assertEquals(1, world.provider.loads)
            assertEquals(Operation.Done, downloads.operation.value)
        }

    @Test
    fun withNothingDueNothingShows() =
        test {
            val downloads = downloads(world.now, world.now)
            val seen = mutableListOf<Operation>()
            backgroundScope.launch { downloads.operation.collect { seen += it } }
            downloads.startIfDue(both)
            advanceUntilIdle()
            runCurrent()
            assertEquals(listOf<Operation>(Operation.Idle), seen)
        }

    @Test
    fun askingTwiceDownloadsOnce() =
        test {
            world.provider.loading = 5.seconds
            val downloads = downloads(world.now)
            downloads.start(setOf(testSource))
            runCurrent()
            downloads.start(setOf(testSource))
            runCurrent()
            assertEquals(1, world.provider.loads)
            assertEquals(Operation.Running, downloads.operation.value)
        }

    @Test
    fun whatHomeIsLoadingIsNotLoadedTwice() =
        test {
            world.provider.loading = 5.seconds
            val downloads = downloads(0)
            backgroundScope.launch { world.refreshSources.stale(setOf(testSource)) }
            runCurrent()
            downloads.startIfDue(setOf(testSource))
            advanceTimeBy(20.seconds)
            assertEquals(1, world.provider.loads)
            assertEquals(Operation.Done, downloads.operation.value)
        }

    @Test
    fun aSourceThatArrivesOrMovesIsToldUntilItsChannelsAreHere() =
        test {
            val downloads = downloads(world.now, world.now)
            val seen = mutableListOf<Set<SourceId>>()
            backgroundScope.launch { world.refreshSources.unloaded(both).collect { seen += it } }
            runCurrent()
            world.sources.all.value =
                world.sources.all.value
                    .map { it.copy(refreshedAtEpochMillis = 0) }
            runCurrent()
            downloads.startIfDue(both)
            advanceTimeBy(1.seconds)
            assertEquals(listOf(emptySet(), both, setOf(SourceId(2)), emptySet()), seen)
        }

    /** Another device can change the login while the channels of the old one are on their way. */
    @Test
    fun channelsOfALoginThatChangedMeanwhileAreLoadedAgain() =
        test {
            world.provider.loading = 5.seconds
            val downloads = downloads(0)
            downloads.start(setOf(testSource))
            runCurrent()
            val moved = testAccount.copy(baseUrl = "http://new.example")
            world.vault.save(testSource, moved)
            advanceTimeBy(20.seconds)
            assertEquals(listOf<ProviderAccount>(testAccount, moved), world.provider.loadedWith)
            assertEquals(Operation.Done, downloads.operation.value)
        }

    @Test
    fun aSourceThatFailsDoesNotStopTheNext() =
        test {
            val downloads = downloads(0, 0)
            world.vault.remove(SourceId(1))
            downloads.start(both)
            advanceUntilIdle()
            runCurrent()
            assertEquals(1, world.provider.loads)
            assertIs<Operation.Failed>(downloads.operation.value)
            assertFailsWith<ProviderException> { world.refreshSources.stale(setOf(SourceId(1))) }
        }
}
