package app.zapitch.presentation

import app.zapitch.presentation.copy.CopyFailedException
import app.zapitch.presentation.copy.CopyHost
import app.zapitch.presentation.copy.CopyState
import app.zapitch.presentation.copy.CopyStep
import app.zapitch.presentation.copy.CopyToDeviceViewModel
import app.zapitch.presentation.copy.CopyUnavailableException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals

internal class CopyToDeviceViewModelTest : ViewModelTest() {
    private var listening = 0
    private val sent = mutableListOf<String>()
    private var step: (CopyStep) -> Unit = {}
    private var fetched = CompletableDeferred<Unit>()
    private val host =
        object : CopyHost {
            override suspend fun send(
                text: suspend () -> String,
                onStep: (CopyStep) -> Unit,
                confirmed: suspend () -> Unit,
            ) {
                listening++
                step = onStep
                try {
                    onStep(CopyStep.Ready("tv:1"))
                    confirmed()
                    sent += text()
                    fetched.await()
                } finally {
                    listening--
                }
            }
        }

    // Created inside each test, after the main dispatcher is installed.
    private val viewModel by lazy { CopyToDeviceViewModel(host) { "secret" } }

    @Test
    fun sendsOnlyOnceTheCodesAreSaidToMatch() =
        test {
            viewModel.start()
            runCurrent()
            assertEquals(CopyState.Waiting("tv:1"), viewModel.state.value)
            viewModel.confirm()
            runCurrent()
            assertEquals(emptyList(), sent, "there's no code to agree to yet")
            step(CopyStep.Found("123456"))
            runCurrent()
            assertEquals(CopyState.Matching("123456"), viewModel.state.value)
            assertEquals(emptyList(), sent)
            viewModel.confirm()
            runCurrent()
            assertEquals(CopyState.Sending, viewModel.state.value)
            assertEquals(listOf("secret"), sent)
            fetched.complete(Unit)
            advanceUntilIdle()
            assertEquals(CopyState.Sent, viewModel.state.value)
            assertEquals(0, listening)
        }

    @Test
    fun leavingStopsListeningAndNothingLateShows() =
        test {
            viewModel.start()
            runCurrent()
            val late = step
            viewModel.stop()
            late(CopyStep.Found("123456"))
            advanceUntilIdle()
            assertEquals(0, listening)
            assertEquals(CopyState.Off, viewModel.state.value)
            viewModel.confirm()
            assertEquals(emptyList(), sent)
        }

    @Test
    fun expiresAfterFiveMinutes() =
        test {
            viewModel.start()
            advanceTimeBy(5 * 60 * 1000 + 1L)
            assertEquals(CopyState.Expired, viewModel.state.value)
            assertEquals(0, listening)
        }

    private fun hostThatThrows(problem: Exception) =
        object : CopyHost {
            override suspend fun send(
                text: suspend () -> String,
                onStep: (CopyStep) -> Unit,
                confirmed: suspend () -> Unit,
            ): Unit = throw problem
        }

    @Test
    fun aCopyThatCannotBeGivenSaysWhyAtOnce() =
        test {
            mapOf(
                CopyUnavailableException() to CopyState.Unavailable,
                CopyFailedException() to CopyState.Failed,
            ).forEach { (problem, state) ->
                val viewModel = CopyToDeviceViewModel(hostThatThrows(problem)) { "" }
                viewModel.start()
                runCurrent()
                assertEquals(state, viewModel.state.value)
            }
        }
}
