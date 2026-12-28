package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.rememberTextFieldState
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKind
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.ondemand.TitleSearchScope
import app.zapitch.presentation.ondemand.TitleSearchUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.PlaceholderPosters
import app.zapitch.tv.ui.component.ScreenFocus
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvTextField
import app.zapitch.tv.ui.shell.rememberFocus
import app.zapitch.tv.ui.theme.ScreenFrame

private const val COLUMNS = 7

@Composable
fun TitleSearchScreen(
    kind: TitleKind,
    /** The category it was opened from, if it was one. */
    category: String?,
    state: TitleSearchUiState,
    onSearch: (String) -> Unit,
    onScope: (TitleSearchScope) -> Unit,
    onDownload: () -> Unit,
    onOpen: (Title) -> Unit,
) {
    val field = rememberTextFieldState(state.text)
    val search by rememberUpdatedState(onSearch)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { search(it) } }
    ScreenFocus { first ->
        ScreenFrame {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TvTextField(
                    state = field,
                    label = stringResource(R.string.search),
                    modifier = Modifier.rememberFocus("search").focusRequester(first),
                    imeAction = ImeAction.Search,
                )
                Scopes(kind, category, state, onScope, onDownload)
                if (state.scope == TitleSearchScope.All) {
                    OperationMessage(state.download, running = stringResource(R.string.downloading))
                }
                if (state.foundNothing) SoftText(stringResource(R.string.nothing_found))
                if (state.searching) {
                    PlaceholderPosters(stringResource(R.string.searching), COLUMNS)
                } else {
                    TitleGrid(state.titles, state.text to state.scope, COLUMNS, onOpen)
                }
            }
        }
    }
}

@Composable
private fun Scopes(
    kind: TitleKind,
    category: String?,
    state: TitleSearchUiState,
    onScope: (TitleSearchScope) -> Unit,
    onDownload: () -> Unit,
) {
    val all = stringResource(if (kind == TitleKind.Movie) R.string.all_movies else R.string.all_shows)
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Segments(
                id = "scope",
                options = if (category == null) listOf(TitleSearchScope.All) else TitleSearchScope.entries,
                selected = state.scope,
                label = { category?.takeIf { _ -> it == TitleSearchScope.Category } ?: all },
                onSelect = onScope,
            )
        }
        // It stays while running, so it doesn't take focus with it.
        if (state.scope == TitleSearchScope.All) Download(state, onDownload)
    }
}

@Composable
private fun Download(
    state: TitleSearchUiState,
    onDownload: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val complete = state.hasEverything
    val label = stringResource(if (complete) R.string.refresh else R.string.download_list)
    if (focused || !complete) SoftText(label)
    // One button throughout, so it keeps focus when the download ends.
    IconAction(
        icon = if (complete) R.drawable.ic_retry else R.drawable.ic_download,
        label = label,
        onClick = { if (state.download != Operation.Running) onDownload() },
        modifier = Modifier.rememberFocus("download").onFocusChanged { focused = it.isFocused },
        small = true,
    )
}
