package app.zapitch.presentation

import app.zapitch.presentation.backup.BackupContent
import app.zapitch.presentation.backup.BackupHost
import app.zapitch.presentation.backup.BackupOffer
import app.zapitch.presentation.backup.BackupUnavailableException
import app.zapitch.presentation.backup.MakeBackupState
import app.zapitch.presentation.backup.MakeBackupViewModel
import app.zapitch.presentation.backup.RecoveryCode
import app.zapitch.presentation.backup.SealedBackup
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class BackupTest : ViewModelTest() {
    private class Host : BackupHost {
        var listening = 0
        var sealed = 0
        var problem: Exception? = null
        lateinit var taken: () -> Unit

        override suspend fun seal(text: String) = SealedBackup(text.encodeToByteArray(), "CODE${++sealed}")

        override suspend fun offer(
            backup: SealedBackup,
            onReady: (String) -> Unit,
            onTaken: () -> Unit,
        ) {
            problem?.let { throw it }
            listening++
            try {
                taken = onTaken
                onReady("http://tv/$listening")
                awaitCancellation()
            } finally {
                listening--
            }
        }
    }

    private val host = Host()
    private val viewModel by lazy { MakeBackupViewModel(host) { BackupContent("secret", listOf("S")) } }
    private val ready = MakeBackupState.Ready(BackupOffer("http://tv/1", "CODE1"), leftOut = listOf("S"))

    @Test
    fun theCodeStaysInSightOnceAPhoneHasTheFile() =
        test {
            viewModel.start()
            assertEquals(MakeBackupState.Starting, viewModel.state.value)
            runCurrent()
            assertEquals(ready, viewModel.state.value)
            host.taken()
            assertEquals(ready.copy(taken = true), viewModel.state.value)
            advanceTimeBy(11 * 60 * 1000L)
            assertEquals(ready.copy(taken = true), viewModel.state.value)
            assertEquals(0, host.listening)
        }

    @Test
    fun theCodeIsTheSameAfterTheScreenWasOff() =
        test {
            viewModel.start()
            runCurrent()
            viewModel.pause()
            runCurrent()
            assertEquals(0, host.listening)
            viewModel.start()
            runCurrent()
            assertEquals(ready, viewModel.state.value, "it may be on paper already")

            host.taken()
            viewModel.pause()
            host.problem = BackupUnavailableException()
            viewModel.start()
            runCurrent()
            assertEquals(ready.copy(taken = true), viewModel.state.value, "even with the network gone")
            assertEquals(1, host.sealed)
        }

    @Test
    fun aBackupNobodyFetchedStopsBeingOfferedButKeepsItsCode() =
        test {
            viewModel.start()
            advanceTimeBy(11 * 60 * 1000L)
            assertEquals(MakeBackupState.Expired, viewModel.state.value)
            assertEquals(0, host.listening)
            viewModel.start()
            runCurrent()
            assertEquals(ready, viewModel.state.value)
        }

    @Test
    fun whatGoesWrongIsSaid() =
        test {
            mapOf(
                BackupUnavailableException() to MakeBackupState.Unavailable,
                IllegalStateException() to MakeBackupState.Failed,
            ).forEach { (problem, state) ->
                host.problem = problem
                viewModel.start()
                runCurrent()
                assertEquals(state, viewModel.state.value)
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
