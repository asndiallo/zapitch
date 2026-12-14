package app.zapitch.tv.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.presentation.backup.MakeBackupState
import app.zapitch.presentation.backup.RecoveryCode
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.StartFocus
import app.zapitch.tv.ui.pairing.QrCode
import app.zapitch.tv.ui.theme.ScreenFrame
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.minutes

private val STAYS_ON = 10.minutes

/** A backup to save with a phone, and the code that opens it. */
@Composable
fun BackupScreen(
    state: MakeBackupState,
    onAgain: () -> Unit,
    onDone: () -> Unit,
) {
    val button = remember { FocusRequester() }
    StartFocus(button)
    val over =
        state == MakeBackupState.Expired || state == MakeBackupState.Unavailable || state == MakeBackupState.Failed
    ScreenFrame {
        if (state is MakeBackupState.Ready) {
            val scan = stringResource(R.string.backup_scan)
            QrCode(state.offer.address, scan, Modifier.size(260.dp).align(Alignment.CenterEnd))
        }
        Column(Modifier.width(520.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.backup_make), style = MaterialTheme.typography.headlineMedium)
            Explanation(state)
            // One button for both, so focus never has to move.
            Button(onClick = if (over) onAgain else onDone, modifier = Modifier.focusRequester(button)) {
                Text(stringResource(if (over) R.string.backup_again else R.string.done))
            }
        }
    }
}

@Composable
private fun Explanation(state: MakeBackupState) {
    when (state) {
        MakeBackupState.Off, MakeBackupState.Starting -> SoftText(stringResource(R.string.backup_starting))
        is MakeBackupState.Ready -> Offer(state)
        MakeBackupState.Expired -> SoftText(stringResource(R.string.backup_expired))
        MakeBackupState.Unavailable -> SoftText(stringResource(R.string.copy_unavailable))
        MakeBackupState.Failed -> SoftText(stringResource(R.string.backup_failed))
    }
}

@Composable
private fun Offer(state: MakeBackupState.Ready) {
    var awake by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(STAYS_ON)
        awake = false
    }
    SoftText(stringResource(R.string.backup_write_code))
    Text(
        RecoveryCode.shown(state.offer.code),
        // Time to find a pen before the screensaver.
        if (awake) Modifier.keepScreenOn() else Modifier,
        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace),
    )
    SoftText(stringResource(R.string.backup_code_once))
    if (state.leftOut.isNotEmpty()) {
        Text(stringResource(R.string.backup_left_out, state.leftOut.joinToString()))
    }
    SoftText(stringResource(if (state.taken) R.string.backup_taken else R.string.backup_scan))
}
