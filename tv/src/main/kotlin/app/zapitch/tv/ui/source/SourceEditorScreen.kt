package app.zapitch.tv.ui.source

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.presentation.source.SourceEditorUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.TvTextField
import app.zapitch.tv.ui.theme.ScreenFrame

/** [state] must be loaded, since the fields start from it. */
@Composable
fun SourceEditorScreen(
    state: SourceEditorUiState,
    onRename: (String) -> Unit,
    onReaddress: (String) -> Unit,
    onSave: () -> Unit,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    ScreenFrame {
        Column(Modifier.width(620.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.edit_source), style = MaterialTheme.typography.headlineMedium)
            Field(state.name, R.string.source_name, onRename, Modifier.focusRequester(first))
            state.address?.let { Field(it, R.string.address, onReaddress, keyboardType = KeyboardType.Uri) }
            Button(onClick = onSave) { Text(stringResource(R.string.save)) }
            OperationMessage(state.operation, running = stringResource(R.string.checking_source))
        }
    }
}

@Composable
private fun Field(
    initial: String,
    label: Int,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val field = rememberTextFieldState(initial)
    val change by rememberUpdatedState(onChange)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { change(it) } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Above the field, since a filled field hides its own label.
        Text(
            stringResource(label),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
        )
        TvTextField(
            state = field,
            label = stringResource(label),
            modifier = modifier,
            keyboardType = keyboardType,
            imeAction = ImeAction.Next,
        )
    }
}
