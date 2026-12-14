package app.zapitch.tv.ui.source

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.presentation.source.SourceEditorUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.RemoveAction
import app.zapitch.tv.ui.component.StartFocus
import app.zapitch.tv.ui.component.TvTextField
import app.zapitch.tv.ui.theme.ScreenFrame

/** [state] must be loaded, since the fields start from it. */
@Composable
fun SourceEditorScreen(
    state: SourceEditorUiState,
    onRename: (String) -> Unit,
    onReaddress: (String) -> Unit,
    onAddGuide: (String) -> Boolean,
    onRemoveGuide: (String) -> Unit,
    onSave: () -> Unit,
) {
    val first = remember { FocusRequester() }
    StartFocus(first)
    ScreenFrame {
        Column(
            Modifier.width(620.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.edit_source), style = MaterialTheme.typography.headlineMedium)
            Field(state.name, R.string.source_name, onRename, Modifier.focusRequester(first))
            state.address?.let { Field(it, R.string.address, onReaddress, keyboardType = KeyboardType.Uri) }
            Guides(state.guides, onAddGuide, onRemoveGuide)
            Button(onClick = onSave) { Text(stringResource(R.string.save)) }
            OperationMessage(state.operation, running = stringResource(R.string.checking_source))
        }
    }
}

/** Guides that fill in the channels the provider's guide lacks, the first one first. */
@Composable
private fun Guides(
    guides: List<String>,
    onAdd: (String) -> Boolean,
    onRemove: (String) -> Unit,
) {
    val field = rememberTextFieldState()
    var rejected by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(R.string.more_guides)
        guides.forEach { address ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(address, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                RemoveAction(stringResource(R.string.remove), { onRemove(address) })
            }
        }
        TvTextField(
            state = field,
            label = stringResource(R.string.add_guide),
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done,
            onDone = {
                rejected = !onAdd(field.text.toString())
                if (!rejected) field.clearText()
            },
        )
        if (rejected) Text(stringResource(R.string.guide_rejected), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun Label(text: Int) =
    Text(
        stringResource(text),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge,
    )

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
        Label(label)
        TvTextField(
            state = field,
            label = stringResource(label),
            modifier = modifier,
            keyboardType = keyboardType,
            imeAction = ImeAction.Next,
        )
    }
}
