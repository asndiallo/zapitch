package app.zapitch.presentation

import app.zapitch.presentation.pairing.PairingHost
import app.zapitch.presentation.pairing.PairingState
import app.zapitch.presentation.pairing.PairingUnavailableException
import app.zapitch.presentation.pairing.PairingViewModel
import app.zapitch.presentation.pairing.SignInSubmission
import app.zapitch.presentation.signin.SignInField
import app.zapitch.presentation.signin.SignInMethod
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

internal class PairingViewModelTest : ViewModelTest() {
    private val submission = SignInSubmission(SignInMethod.M3u, mapOf(SignInField.PlaylistUrl to "s3cret"))
    private val incoming = CompletableDeferred<SignInSubmission>()
    private var listening = 0
    private val received = mutableListOf<SignInSubmission>()
    private val host =
        PairingHost { onReady ->
            listening++
            try {
                onReady("http://tv/#s3cret")
                incoming.await()
            } finally {
                listening--
            }
        }

    // Created inside each test, after the main dispatcher is installed.
    private val viewModel by lazy { PairingViewModel(host) }

    private fun start() = viewModel.start { received += it }

    @Test
    fun deliversOneSubmissionThenStopsListening() =
        test {
            start()
            runCurrent()
            assertEquals(PairingState.Ready("http://tv/#s3cret"), viewModel.state.value)
            incoming.complete(submission)
            advanceUntilIdle()
            assertEquals(listOf(submission), received)
            assertEquals(PairingState.Received, viewModel.state.value)
            assertEquals(0, listening)
        }

    @Test
    fun expiresAfterFiveMinutes() =
        test {
            start()
            advanceTimeBy(5 * 60 * 1000 + 1L)
            assertEquals(PairingState.Expired, viewModel.state.value)
            assertEquals(0, listening)
        }

    @Test
    fun leavingStopsListening() =
        test {
            start()
            runCurrent()
            viewModel.stop()
            runCurrent()
            assertEquals(0, listening)
            assertEquals(PairingState.Off, viewModel.state.value)
        }

    @Test
    fun startingAgainReplacesTheOldCode() =
        test {
            start()
            runCurrent()
            start()
            runCurrent()
            assertEquals(1, listening)
        }

    @Test
    fun reportsMissingNetwork() =
        test {
            val offline = PairingViewModel { throw PairingUnavailableException() }
            offline.start {}
            advanceUntilIdle()
            assertEquals(PairingState.Unavailable, offline.state.value)
        }

    @Test
    fun neverPrintsSecrets() {
        assertFalse("s3cret" in submission.toString())
        assertFalse("s3cret" in PairingState.Ready("http://tv/#s3cret").toString())
    }
}
