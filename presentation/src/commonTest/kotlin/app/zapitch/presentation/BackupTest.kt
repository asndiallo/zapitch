package app.zapitch.presentation

import app.zapitch.presentation.backup.BackupHost
import app.zapitch.presentation.backup.BackupOffer
import app.zapitch.presentation.backup.BackupUnavailableException
import app.zapitch.presentation.backup.MakeBackupState
import app.zapitch.presentation.backup.MakeBackupViewModel
import app.zapitch.presentation.backup.RecoveryCode
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class BackupTest : ViewModelTest() {
    private val offer = BackupOffer("http://tv", "CODE")
    private var listening = 0
    private var ready: (BackupOffer) -> Unit = {}
    private var taken: () -> Unit = {}
    private val host =
        BackupHost { text, onReady, onTaken ->
            listening++
            try {
                text()
                ready = onReady
                taken = onTaken
                onReady(offer)
                awaitCancellation()
            } finally {
                listening--
            }
        }

    private val viewModel by lazy { MakeBackupViewModel(host) { "secret" } }

    @Test
    fun theCodeStaysInSightOnceAPhoneHasTheFile() =
        test {
            viewModel.start()
            assertEquals(MakeBackupState.Starting, viewModel.state.value)
            runCurrent()
            assertEquals(MakeBackupState.Ready(offer), viewModel.state.value)
            taken()
            assertEquals(MakeBackupState.Ready(offer, taken = true), viewModel.state.value)
            advanceTimeBy(11 * 60 * 1000L)
            assertEquals(MakeBackupState.Ready(offer, taken = true), viewModel.state.value)
            assertEquals(0, listening)
        }

    @Test
    fun aCodeThatOpensNothingExpires() =
        test {
            viewModel.start()
            advanceTimeBy(11 * 60 * 1000L)
            assertEquals(MakeBackupState.Expired, viewModel.state.value)
            assertEquals(0, listening)
        }

    @Test
    fun leavingStopsListeningAndNothingLateShows() =
        test {
            viewModel.start()
            runCurrent()
            viewModel.stop()
            ready(offer)
            taken()
            runCurrent()
            assertEquals(MakeBackupState.Off, viewModel.state.value)
            assertEquals(0, listening)
        }

    @Test
    fun whatGoesWrongIsSaid() =
        test {
            mapOf(
                BackupUnavailableException() to MakeBackupState.Unavailable,
                IllegalStateException() to MakeBackupState.Failed,
            ).forEach { (problem, state) ->
                val failing = MakeBackupViewModel({ _, _, _ -> throw problem }) { "" }
                failing.start()
                runCurrent()
                assertEquals(state, failing.state.value)
            }
        }

    @Test
    fun aCodeIsUnderstoodHoweverItIsTyped() {
        var next = 0
        val code = RecoveryCode.make { next++ % it }
        assertEquals("0123456789ABCDEFGHJK", code)
        assertEquals("0123-4567-89AB-CDEF-GHJK", RecoveryCode.shown(code))
        listOf(RecoveryCode.shown(code), "o l23 4567-89abcdef ghjk", "OI23456789ABCDEFGHJK").forEach {
            assertEquals(code, RecoveryCode.of(it), it)
        }
        listOf("", "0123", code + "0", code.replace('A', 'U'), code.replace('A', 'é')).forEach {
            assertNull(RecoveryCode.of(it), it)
        }
    }
}
