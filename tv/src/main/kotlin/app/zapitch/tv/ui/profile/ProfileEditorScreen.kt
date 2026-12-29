package app.zapitch.tv.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.usecase.ForgetRemovedProfiles
import app.zapitch.presentation.profile.NewPinStep
import app.zapitch.presentation.profile.ProfileEditorUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.ActionCard
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.StartFocus
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.TvTextField
import app.zapitch.tv.ui.component.checkedTitle
import app.zapitch.tv.ui.lock.PinPanel
import app.zapitch.tv.ui.theme.ScreenFrame

@Composable
fun ProfileEditorScreen(
    state: ProfileEditorUiState,
    /** Whether removing it removes it from other devices too. */
    synced: Boolean,
    onRename: (String) -> Unit,
    onNextColor: () -> Unit,
    onToggleSource: (SourceId) -> Unit,
    onToggleKids: () -> Unit,
    onChoosePin: () -> Unit,
    onRemovePin: () -> Unit,
    onPinDigit: (Int) -> Unit,
    onPinDelete: () -> Unit,
    onCancelPin: () -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    onKeep: () -> Unit,
    onConfirmRemove: () -> Unit,
) {
    state.newPin?.let { step ->
        NewPinPad(step, state.newPinTyped, onPinDigit, onPinDelete, onCancelPin)
    }
    val first = remember { FocusRequester() }
    val name = rememberTextFieldState(state.name)
    val rename by rememberUpdatedState(onRename)
    LaunchedEffect(name) { snapshotFlow { name.text.toString() }.collect { rename(it) } }
    StartFocus(first)

    ScreenFrame {
        Column(
            Modifier.width(560.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(if (state.isNew) R.string.add_profile else R.string.edit_profile),
                style = MaterialTheme.typography.headlineMedium,
            )
            TvTextField(
                state = name,
                label = stringResource(R.string.profile_name),
                modifier = Modifier.focusRequester(first),
                imeAction = ImeAction.Next,
            )
            TvRow(
                stringResource(R.string.color),
                onNextColor,
                leading = { ProfileBadge(state.name, state.color) },
            )
            TvRow(
                checkedTitle(stringResource(R.string.kids_profile), state.kids),
                onToggleKids,
                supporting = stringResource(R.string.kids_profile_detail),
            )
            Text(stringResource(R.string.pin), style = MaterialTheme.typography.titleMedium)
            TvRow(
                stringResource(if (state.hasPin) R.string.pin_change else R.string.pin_set),
                onChoosePin,
                mark = R.drawable.ic_lock,
            )
            // A kids profile can't be without one.
            if (state.hasPin && !state.kids) TvRow(stringResource(R.string.pin_remove), onRemovePin)
            Text(stringResource(R.string.sources), style = MaterialTheme.typography.titleMedium)
            state.sources.forEach { source ->
                TvRow(checkedTitle(source.name, source.selected), { onToggleSource(source.id) })
            }
            // Stacked, so Down always reaches Save before Remove.
            Button(onClick = onSave) { Text(stringResource(R.string.save)) }
            if (!state.isNew) {
                OutlinedButton(onClick = onRemove) { Text(stringResource(R.string.remove_profile)) }
            }
        }
    }
    if (state.removeRequested) RemoveQuestion(state.profile?.name ?: state.name, synced, onKeep, onConfirmRemove)
}

/** Keeping it is what a stray press does: it's the first button, and Back. */
@Composable
private fun RemoveQuestion(
    name: String,
    synced: Boolean,
    onKeep: () -> Unit,
    onRemove: () -> Unit,
) {
    ActionCard(
        title = stringResource(R.string.remove_profile_question, name),
        detail =
            pluralStringResource(
                if (synced) R.plurals.remove_profile_detail_everywhere else R.plurals.remove_profile_detail,
                ForgetRemovedProfiles.KEPT_DAYS,
                ForgetRemovedProfiles.KEPT_DAYS,
            ),
        onDismiss = onKeep,
    ) { first ->
        IconAction(R.drawable.ic_check, stringResource(R.string.keep_profile), onKeep, first)
        IconAction(R.drawable.ic_delete, stringResource(R.string.remove_profile), onRemove)
    }
}

/** Over the editor, in a window of its own, so focus is back on its row once the PIN is chosen. */
@Composable
private fun NewPinPad(
    step: NewPinStep,
    typed: Int,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    Popup(onDismissRequest = onCancel, properties = PopupProperties(focusable = true)) {
        PinPanel(
            title =
                stringResource(
                    when (step) {
                        NewPinStep.Choose -> R.string.pin_choose
                        NewPinStep.Confirm -> R.string.pin_confirm
                        NewPinStep.Retry -> R.string.pin_retry
                    },
                ),
            typed = typed,
            message = null,
            onDigit = onDigit,
            onDelete = onDelete,
        )
    }
}
