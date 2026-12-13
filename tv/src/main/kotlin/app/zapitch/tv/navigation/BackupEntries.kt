package app.zapitch.tv.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.core.CopyText
import app.zapitch.domain.model.LockedAction
import app.zapitch.domain.model.ProfileId
import app.zapitch.presentation.backup.MakeBackupViewModel
import app.zapitch.presentation.backup.RestoreState
import app.zapitch.presentation.backup.RestoreViewModel
import app.zapitch.presentation.lock.LockGate
import app.zapitch.presentation.pairing.PairingViewModel
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.ui.backup.BackupScreen
import app.zapitch.tv.ui.backup.RestoreScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun BackupEntry(
    container: AppContainer,
    onDone: () -> Unit,
) {
    val viewModel =
        viewModel { MakeBackupViewModel(container.backupHost, container.core::gatherBackup) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Nothing can be had from this TV once this is left.
    LifecycleStartEffect(Unit) {
        viewModel.start()
        onStopOrDispose { viewModel.pause() }
    }
    BackupScreen(state, onAgain = viewModel::start, onDone = onDone)
}

@Composable
internal fun RestoreEntry(
    container: AppContainer,
    onDone: () -> Unit,
    /** Null on a new TV, where there's nobody's profile to replace yet. */
    watching: ProfileId? = null,
    gate: LockGate = remember { LockGate() },
) {
    val restore =
        viewModel(key = "restore") {
            // Reading a large one would hold up the screen.
            RestoreViewModel(container.core.restoreProfiles, watching) {
                withContext(Dispatchers.Default) { CopyText.copy(it) }
            }
        }
    val phone = viewModel(key = "restore-phone") { PairingViewModel(container.restoreHost) }
    val state by restore.state.collectAsStateWithLifecycle()
    val pairing by phone.state.collectAsStateWithLifecycle()
    val listen = { phone.start(restore::open) }
    LifecycleStartEffect(Unit) {
        if (restore.state.value == RestoreState.Idle) listen()
        onStopOrDispose { phone.stop() }
    }
    val leave = {
        restore.reset()
        onDone()
    }
    // Not while it runs: there's nothing left to stop that would leave things clearer.
    BackHandler { if (state != RestoreState.Running) leave() }
    RestoreScreen(
        pairing = pairing,
        state = state,
        onNewCode = listen,
        onToggle = { index, profile ->
            val locked = profile.locked
            if (locked == null || !profile.canBeChosen) {
                restore.toggle(index)
            } else {
                gate.run(LockedAction.Edit(locked, watching)) { restore.unlock(index) }
            }
        },
        onRestore = restore::restore,
        onAgain = {
            restore.reset()
            listen()
        },
        onDone = leave,
    )
}
