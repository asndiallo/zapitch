package app.zapitch.tv.ui.source

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.Source
import app.zapitch.domain.model.SourceId
import app.zapitch.presentation.source.SourcesUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.shell.rememberFocus

@Composable
fun SourcesPane(
    state: SourcesUiState,
    /** Whether removing one removes it from other devices too. */
    synced: Boolean,
    onAdd: () -> Unit,
    onEdit: (SourceId) -> Unit,
    onRefresh: (SourceId) -> Unit,
    onRemove: (SourceId) -> Unit,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(onClick = onAdd, modifier = Modifier.rememberFocus("add-source")) {
            Text(stringResource(R.string.add_source))
        }
        OperationMessage(
            state.operation,
            running = stringResource(R.string.loading_channels),
            done = stringResource(R.string.refresh_done),
        )
        state.sources.forEach { source ->
            SourceRow(
                source,
                confirmation = removeConfirmation(synced).takeIf { state.removeRequested == source.id },
                onEdit = { onEdit(source.id) },
                onRefresh = { onRefresh(source.id) },
                onRemove = { onRemove(source.id) },
            )
        }
    }
}

private fun removeConfirmation(synced: Boolean): Int =
    if (synced) R.string.remove_source_confirm_everywhere else R.string.remove_source_confirm

@Composable
private fun SourceRow(
    source: Source,
    /** Once removing was asked for. */
    confirmation: Int?,
    onEdit: () -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit,
) {
    val first = remember { FocusRequester() }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(source.name, style = MaterialTheme.typography.titleMedium)
        // Entered at Edit, so moving down never lands on Remove.
        Row(
            Modifier.fillMaxWidth().focusRestorer(first).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            IconAction(
                R.drawable.ic_edit,
                stringResource(R.string.edit),
                onEdit,
                Modifier.focusRequester(first).rememberFocus("edit/${source.id.value}"),
            )
            IconAction(R.drawable.ic_retry, stringResource(R.string.refresh), onRefresh)
            IconAction(
                R.drawable.ic_delete,
                stringResource(confirmation ?: R.string.remove),
                onRemove,
                warning = confirmation != null,
            )
        }
    }
}
