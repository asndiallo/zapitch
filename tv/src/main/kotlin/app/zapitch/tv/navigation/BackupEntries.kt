package app.zapitch.tv.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.core.CopyText
import app.zapitch.presentation.backup.MakeBackupViewModel
import app.zapitch.presentation.backup.RestoreState
import app.zapitch.presentation.backup.RestoreViewModel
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
        viewModel { MakeBackupViewModel(container.backupHost) { CopyText.of(container.core.gatherCopy()) } }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Nothing can be had from this TV once this is left.
    LifecycleStartEffect(Unit) {
        viewModel.start()
        onStopOrDispose { viewModel.stop() }
    }
    BackupScreen(state, onAgain = viewModel::start, onDone = onDone)
}

@Composable
internal fun RestoreEntry(
    container: AppContainer,
    onDone: () -> Unit,
) {
    val restore =
        viewModel(key = "restore") {
            // Reading a large one would hold up the screen.
            RestoreViewModel(container.core.restoreProfiles) { withContext(Dispatchers.Default) { CopyText.copy(it) } }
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
        onToggle = restore::toggle,
        onRestore = restore::restore,
        onAgain = {
            restore.reset()
            listen()
        },
        onDone = leave,
    )
}
