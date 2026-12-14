package app.zapitch.presentation

import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.DeviceKey
import app.zapitch.domain.model.PairedDevice
import app.zapitch.presentation.sync.PairFailedException
import app.zapitch.presentation.sync.PairHost
import app.zapitch.presentation.sync.PairState
import app.zapitch.presentation.sync.PairStep
import app.zapitch.presentation.sync.PairUnavailableException
import app.zapitch.presentation.sync.PairViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals

internal class PairViewModelTest : ViewModelTest() {
    private val mac = PairedDevice(DeviceId("mac"), "Office", DeviceKey("key"))
    private var listening = 0
    private var agreed = 0
    private var step: (PairStep) -> Unit = {}
    private var answered = CompletableDeferred<PairedDevice>()
    private val host =
        object : PairHost {
            override suspend fun pair(
                onStep: (PairStep) -> Unit,
                confirmed: suspend () -> Unit,
            ): PairedDevice {
                listening++
                step = onStep
                try {
                    onStep(PairStep.Ready("tv:1"))
                    confirmed()
                    agreed++
                    return answered.await()
                } finally {
                    listening--
                }
            }
        }

    // Created inside each test, after the main dispatcher is installed.
    private val viewModel by lazy { PairViewModel(host) }

    @Test
    fun pairsOnlyOnceTheCodesAreSaidToMatch() =
        test {
            viewModel.start()
            runCurrent()
            assertEquals(PairState.Waiting("tv:1"), viewModel.state.value)
            viewModel.confirm()
            runCurrent()
            assertEquals(0, agreed, "there's no code to agree to yet")
            step(PairStep.Found("123456"))
            runCurrent()
            assertEquals(PairState.Matching("123456"), viewModel.state.value)
            assertEquals(0, agreed)
            viewModel.confirm()
            runCurrent()
            assertEquals(PairState.Finishing, viewModel.state.value)
            assertEquals(1, agreed)
            answered.complete(mac)
            advanceUntilIdle()
            assertEquals(PairState.Paired("Office"), viewModel.state.value)
            assertEquals(0, listening)
        }

    @Test
    fun leavingStopsListeningAndNothingLateShows() =
        test {
            viewModel.start()
            runCurrent()
            val late = step
            viewModel.stop()
            late(PairStep.Found("123456"))
            advanceUntilIdle()
            assertEquals(0, listening)
            assertEquals(PairState.Off, viewModel.state.value)
            viewModel.confirm()
            assertEquals(0, agreed)
        }

    @Test
    fun expiresAfterFiveMinutes() =
        test {
            viewModel.start()
            advanceTimeBy(5 * 60 * 1000 + 1L)
            assertEquals(PairState.Expired, viewModel.state.value)
            assertEquals(0, listening)
        }

    private fun hostThatThrows(problem: Exception) =
        object : PairHost {
            override suspend fun pair(
                onStep: (PairStep) -> Unit,
                confirmed: suspend () -> Unit,
            ): PairedDevice = throw problem
        }

    @Test
    fun pairingThatCannotBeDoneSaysWhyAtOnce() =
        test {
            mapOf(
                PairUnavailableException() to PairState.Unavailable,
                PairFailedException() to PairState.Failed,
            ).forEach { (problem, state) ->
                val viewModel = PairViewModel(hostThatThrows(problem))
                viewModel.start()
                runCurrent()
                assertEquals(state, viewModel.state.value)
            }
        }
}
