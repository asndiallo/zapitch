package app.zapitch.tv.ui.pairing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import app.zapitch.presentation.pairing.PairingState
import app.zapitch.tv.R

@Composable
internal fun PairingPanel(
    state: PairingState,
    onNewCode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (state) {
            PairingState.Off -> {}

            is PairingState.Ready -> {
                Text(stringResource(R.string.pairing_title), style = MaterialTheme.typography.titleMedium)
                QrCode(state.address, stringResource(R.string.pairing_title), Modifier.size(220.dp))
                Hint(R.string.pairing_hint)
            }

            PairingState.Received -> {
                Hint(R.string.pairing_received)
            }

            PairingState.Expired -> {
                Hint(R.string.pairing_expired)
                OutlinedButton(onClick = onNewCode) { Text(stringResource(R.string.pairing_new_code)) }
            }

            PairingState.Unavailable -> {
                Hint(R.string.pairing_unavailable)
                OutlinedButton(onClick = onNewCode) { Text(stringResource(R.string.pairing_new_code)) }
            }
        }
    }
}

@Composable
private fun Hint(text: Int) {
    Text(
        stringResource(text),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium,
    )
}
