package app.zapitch.tv.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import app.zapitch.presentation.backup.BackedUpProfile
import app.zapitch.presentation.backup.RestoreState
import app.zapitch.presentation.pairing.PairingState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.checkedTitle
import app.zapitch.tv.ui.component.message
import app.zapitch.tv.ui.pairing.PairingPanel
import app.zapitch.tv.ui.pairing.PairingWords
import app.zapitch.tv.ui.profile.ProfileBadge
import app.zapitch.tv.ui.theme.ScreenFrame

private val words =
    PairingWords(R.string.restore_phone, R.string.pairing_hint, R.string.restore_received, R.string.copy_unavailable)

/** Takes a backup from a phone, then has the person choose what to put back from it. */
@Composable
fun RestoreScreen(
    pairing: PairingState,
    state: RestoreState,
    onNewCode: () -> Unit,
    onToggle: (Int, BackedUpProfile) -> Unit,
    onRestore: () -> Unit,
    onAgain: () -> Unit,
    onDone: () -> Unit,
) {
    ScreenFrame {
        if (state == RestoreState.Idle) {
            PairingPanel(pairing, onNewCode, Modifier.width(280.dp).align(Alignment.CenterEnd), words)
        }
        Column(Modifier.width(520.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.backup_restore), style = MaterialTheme.typography.headlineMedium)
            when (state) {
                RestoreState.Idle, RestoreState.Reading -> {
                    SoftText(stringResource(R.string.restore_explanation))
                    FirstButton(R.string.cancel, onDone)
                }

                is RestoreState.Choosing -> {
                    Choices(state, onToggle, onRestore)
                }

                RestoreState.Running -> {
                    SoftText(stringResource(R.string.restore_running))
                }

                is RestoreState.Done -> {
                    SoftText(stringResource(R.string.restore_done))
                    if (state.unloaded.isNotEmpty()) {
                        SoftText(stringResource(R.string.restore_unloaded, state.unloaded.joinToString()))
                    }
                    FirstButton(R.string.done, onDone)
                }

                RestoreState.Unusable -> {
                    SoftText(stringResource(R.string.restore_unusable))
                    FirstButton(R.string.restore_again, onAgain)
                }

                is RestoreState.Failed -> {
                    SoftText(stringResource(state.error.message))
                    SoftText(stringResource(R.string.restore_unchanged))
                    FirstButton(R.string.restore_again, onAgain)
                }
            }
        }
    }
}

@Composable
private fun Choices(
    state: RestoreState.Choosing,
    onToggle: (Int, BackedUpProfile) -> Unit,
    onRestore: () -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    SoftText(stringResource(R.string.restore_choose))
    LazyColumn(
        contentPadding = PaddingValues(bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(state.profiles) { index, profile ->
            TvRow(
                title = checkedTitle(profile.name, profile.chosen),
                onClick = { onToggle(index, profile) },
                modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                selected = profile.chosen,
                supporting = note(profile)?.let { stringResource(it) },
                leading = { ProfileBadge(profile.name, profile.color, locked = profile.locked != null) },
            )
        }
        // After the profiles, so replacing is never the first thing a press reaches.
        item {
            Button(onClick = onRestore, enabled = state.canRestore) {
                Text(stringResource(if (state.confirming) R.string.restore_confirm else R.string.restore))
            }
        }
    }
}

private fun note(profile: BackedUpProfile): Int? =
    when {
        !profile.canBeChosen -> R.string.restore_cannot_replace
        profile.locked != null -> R.string.restore_locked
        profile.replaces -> R.string.restore_replaces
        profile.incomplete -> R.string.restore_incomplete
        else -> null
    }

/** The only thing to press in its step, so it takes focus. */
@Composable
private fun FirstButton(
    label: Int,
    onClick: () -> Unit,
) {
    key(label) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedButton(onClick = onClick, modifier = Modifier.focusRequester(focus)) { Text(stringResource(label)) }
    }
}
