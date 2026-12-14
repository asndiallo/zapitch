package app.zapitch.tv.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.PairedDevice
import app.zapitch.presentation.sync.PairState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.RemoveAction
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.rememberFocus

/** Keeps this TV the same as another device, or its logins and profiles in a backup. */
@Composable
fun DevicesPane(
    state: PairState,
    devices: List<PairedDevice>,
    onStart: () -> Unit,
    onConfirm: () -> Unit,
    onStop: () -> Unit,
    onRemove: (DeviceId) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PairSteps(state, onStart, onConfirm, onStop, Modifier.rememberFocus("pair"))
        // Only the step at hand, until it's over.
        if (state.isOpen) return@Column
        TvRow(
            title = stringResource(R.string.backup_make),
            onClick = onBackup,
            modifier = Modifier.rememberFocus("backup"),
            supporting = stringResource(R.string.backup_about),
        )
        TvRow(stringResource(R.string.backup_restore), onRestore, Modifier.rememberFocus("restore"))
        // Last, so that nothing is removed on the way to the rest.
        if (devices.isNotEmpty()) {
            Text(
                stringResource(R.string.synced_with),
                Modifier.padding(top = 16.dp, bottom = 6.dp),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        devices.forEach { device ->
            Row(
                Modifier.padding(start = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(device.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                RemoveAction(stringResource(R.string.stop_syncing), { onRemove(device.id) })
            }
        }
    }
}
