package app.zapitch.tv.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.presentation.copy.CopyState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.rememberFocus

/** Copies this TV's logins and profiles to another device, or keeps them for later. */
@Composable
fun DevicesPane(
    state: CopyState,
    onStart: () -> Unit,
    onConfirm: () -> Unit,
    onStop: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Explanation(state)
        }
        if (state is CopyState.Matching) {
            // Above the row that has focus, so a press meant for that one never sends a login.
            TvRow(stringResource(R.string.copy_match), onConfirm, Modifier.rememberFocus("copy-match"))
        }
        val listening = state is CopyState.Starting || state is CopyState.Waiting || state is CopyState.Sending
        TvRow(
            title =
                stringResource(
                    when {
                        state is CopyState.Matching -> R.string.copy_differ
                        listening -> R.string.copy_stop
                        else -> R.string.copy_start
                    },
                ),
            onClick = if (listening || state is CopyState.Matching) onStop else onStart,
            modifier = Modifier.rememberFocus("copy"),
        )
        if (!listening && state !is CopyState.Matching) {
            TvRow(
                title = stringResource(R.string.backup_make),
                onClick = onBackup,
                modifier = Modifier.rememberFocus("backup"),
                supporting = stringResource(R.string.backup_about),
            )
            TvRow(stringResource(R.string.backup_restore), onRestore, Modifier.rememberFocus("restore"))
        }
    }
}

@Composable
private fun Explanation(state: CopyState) {
    when (state) {
        CopyState.Off, CopyState.Starting -> {
            SoftText(stringResource(R.string.copy_explanation))
        }

        is CopyState.Waiting -> {
            SoftText(stringResource(R.string.copy_waiting))
            SoftText(stringResource(R.string.copy_address, state.address))
        }

        is CopyState.Matching -> {
            Text(
                "${state.code.take(3)} ${state.code.drop(3)}",
                style = MaterialTheme.typography.displayMedium.copy(letterSpacing = 4.sp),
            )
            SoftText(stringResource(R.string.copy_compare))
        }

        CopyState.Sending -> {
            SoftText(stringResource(R.string.copy_sending))
        }

        CopyState.Sent -> {
            SoftText(stringResource(R.string.copy_sent))
        }

        CopyState.Expired -> {
            SoftText(stringResource(R.string.copy_expired))
        }

        CopyState.Unavailable -> {
            SoftText(stringResource(R.string.copy_unavailable))
        }

        CopyState.Failed -> {
            SoftText(stringResource(R.string.copy_failed))
        }
    }
}
