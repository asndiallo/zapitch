package app.zapitch.presentation

import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec
import app.zapitch.domain.port.CatchUpSource
import app.zapitch.domain.port.RecordingAddresses
import app.zapitch.domain.usecase.CatchUp
import app.zapitch.presentation.catchup.CatchUpViewModel
import app.zapitch.presentation.catchup.RecordingViewModel
import app.zapitch.presentation.catchup.recorded
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.UiError
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals

internal class CatchUpTest : ViewModelTest() {
    private val hour = 3_600_000L
    private val world = FakeWorld().apply { now = 1_000 * hour }
    private val channel = testChannel(1).copy(archiveDays = 2)

    private fun programme(
        title: String,
        startHour: Int,
        hours: Int = 1,
    ) = Programme(title, null, startHour * hour, (startHour + hours) * hour)

    private val provider =
        object : CatchUpSource {
            var all: List<Programme>? = emptyList()
            var failure: ProviderException? = null
            val located = mutableListOf<Programme>()
            val templates = mutableListOf<String?>()

            override suspend fun recordings(
                account: ProviderAccount,
                stream: StreamSpec,
            ): List<Programme>? {
                failure?.let { throw it }
                return all
            }

            override suspend fun locate(
                account: ProviderAccount,
                stream: StreamSpec,
                programme: Programme,
                format: StreamFormat,
                nowMillis: Long,
            ): StreamLocation {
                failure?.let { throw it }
                located += programme
                templates += stream.catchUp
                return StreamLocation("s3cret/${stream.ref}")
            }
        }

    private val addresses = RecordingAddresses { if (it == channel.key) "http://s/{utc}" else null }

    private suspend fun catchUp(): CatchUp {
        world.vault.save(testSource, testAccount)
        return CatchUp(provider, world.guide, addresses, world.vault, world.settings, world.clock)
    }

    @Test
    fun showsOnlyWhatIsOverAndStillKeptNewestFirst() =
        test {
            provider.all =
                listOf(
                    programme("Old", 960),
                    programme("Deleted by now", 940),
                    programme("New", 998),
                    programme("New again", 998),
                    programme("Still on", 999, 2),
                    programme("Backwards", 990, -1),
                    programme(" ", 980),
                )
            val viewModel = CatchUpViewModel(channel, catchUp())
            advanceUntilIdle()
            assertEquals(
                listOf("New", "Old"),
                viewModel.state.value.programmes
                    .map { it.title },
            )
            assertEquals(Operation.Done, viewModel.state.value.loading)
        }

    @Test
    fun aProviderThatListsNothingLeavesItToTheGuide() =
        test {
            provider.all = null
            world.guide.programmes.value =
                mapOf("g" to listOf(programme("Old", 960), programme("Gone", 940), programme("Now", 999, 2)))
            val viewModel = CatchUpViewModel(channel.copy(guideId = "g"), catchUp())
            advanceUntilIdle()
            assertEquals(
                listOf("Old"),
                viewModel.state.value.programmes
                    .map { it.title },
            )
            val withoutGuide = CatchUpViewModel(channel, catchUp())
            advanceUntilIdle()
            assertEquals(emptyList(), withoutGuide.state.value.programmes)
        }

    @Test
    fun aFailureCanBeTriedAgain() =
        test {
            provider.failure = ProviderException.Unreachable()
            val viewModel = CatchUpViewModel(channel, catchUp())
            advanceUntilIdle()
            assertEquals(Operation.Failed(UiError.Unreachable), viewModel.state.value.loading)
            provider.failure = null
            provider.all = listOf(programme("New", 998))
            viewModel.load()
            advanceUntilIdle()
            assertEquals(1, viewModel.state.value.programmes.size)
        }

    @Test
    fun playsPastTheListedEndButNotIntoTheFuture() =
        test {
            RecordingViewModel(channel, programme("Match", 990), catchUp())
            RecordingViewModel(channel, programme("Just over", 999), catchUp())
            advanceUntilIdle()
            assertEquals(listOf(991 * hour + 600_000, 1_000 * hour), provider.located.map { it.endMillis })
        }

    @Test
    fun aRecordingIsLocatedWithItsChannelsAddressThoughListsDontCarryIt() =
        test {
            assertEquals(null, channel.stream.catchUp)
            RecordingViewModel(channel, programme("Match", 990), catchUp())
            RecordingViewModel(testChannel(2).copy(archiveDays = 2), programme("Match", 990), catchUp())
            advanceUntilIdle()
            assertEquals(listOf("http://s/{utc}", null), provider.templates)
        }

    @Test
    fun reloadingGoesOnWherePlaybackWas() =
        test {
            val viewModel = RecordingViewModel(channel, programme("Match", 990), catchUp())
            advanceUntilIdle()
            assertEquals(
                1,
                viewModel.state.value.stream
                    ?.number,
            )
            viewModel.onProgress(90_000)
            viewModel.reload()
            advanceUntilIdle()
            assertEquals(90_000, viewModel.state.value.startAtMillis)
            assertEquals(
                2,
                viewModel.state.value.stream
                    ?.number,
            )
            viewModel.onEnded()
            assertEquals(true, viewModel.state.value.finished)
        }

    @Test
    fun theQualityBeingWatchedComesFirstIfItIsRecorded() {
        val plain = testChannel(2)
        val other = testChannel(3).copy(archiveDays = 1)
        val station = Station("S", listOf(plain, other, channel), plain)
        assertEquals(channel, station.recorded(channel))
        assertEquals(other, station.recorded(plain))
        assertEquals(null, Station("S", listOf(plain), plain).recorded())
    }
}
