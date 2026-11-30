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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import app.zapitch.domain.model.SourceId
import app.zapitch.presentation.profile.ProfileEditorUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.TvTextField
import app.zapitch.tv.ui.component.checkedTitle
import app.zapitch.tv.ui.theme.ScreenFrame

@Composable
fun ProfileEditorScreen(
    state: ProfileEditorUiState,
    onRename: (String) -> Unit,
    onNextColor: () -> Unit,
    onToggleSource: (SourceId) -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val name = rememberTextFieldState(state.name)
    val rename by rememberUpdatedState(onRename)
    LaunchedEffect(name) { snapshotFlow { name.text.toString() }.collect { rename(it) } }
    LaunchedEffect(Unit) { first.requestFocus() }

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
            Text(stringResource(R.string.sources), style = MaterialTheme.typography.titleMedium)
            state.sources.forEach { source ->
                TvRow(checkedTitle(source.name, source.selected), { onToggleSource(source.id) })
            }
            // Stacked, so Down always reaches Save before Remove.
            Button(onClick = onSave) { Text(stringResource(R.string.save)) }
            if (!state.isNew) {
                OutlinedButton(onClick = onRemove) {
                    Text(
                        stringResource(if (state.removeRequested) R.string.remove_profile_confirm else R.string.remove),
                    )
                }
            }
        }
    }
}
