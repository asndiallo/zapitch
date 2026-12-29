package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategory
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.ondemand.TitleBrowserUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.PlaceTitle
import app.zapitch.tv.ui.component.PlaceholderPosters
import app.zapitch.tv.ui.component.PlaceholderRows
import app.zapitch.tv.ui.component.PlaceholderSegments
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.LocalFocusMemory
import app.zapitch.tv.ui.shell.rememberFocus

private const val COLUMNS = 5

/** Every category: language, then category, then posters. */
@Composable
fun TitleBrowser(
    title: String,
    state: TitleBrowserUiState,
    onGroup: (String) -> Unit,
    onCategory: (TitleCategory) -> Unit,
    onOpen: (Title) -> Unit,
    /** The category being looked at, if any has loaded. */
    onSearch: (TitleCategory?) -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Top(title, state, onGroup, onSearch)
        if (state.loading == Operation.Done && state.groups.isEmpty()) SoftText(stringResource(R.string.no_titles))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.width(220.dp)) { Categories(state, onCategory) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val loading = stringResource(R.string.loading_titles)
                // Titles already there stay on screen while newer ones load.
                when {
                    state.titles.isNotEmpty() && state.loading !is Operation.Failed -> Unit
                    state.loading == Operation.Running -> PlaceholderPosters(loading, COLUMNS)
                    else -> OperationMessage(state.loading, running = loading)
                }
                TitleGrid(state.titles, state.category, COLUMNS, onOpen)
            }
        }
    }
}

/** The buttons are where the rows have theirs. */
@Composable
private fun Top(
    title: String,
    state: TitleBrowserUiState,
    onGroup: (String) -> Unit,
    onSearch: (TitleCategory?) -> Unit,
) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
    // All of it is level with the round button, the tallest.
    Box(Modifier.padding(top = 7.dp)) { PlaceTitle(title) }
    Row(
        Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
    ) {
        Box(Modifier.weight(1f, fill = false).padding(top = 8.dp)) {
            if (state.groups.isEmpty() && state.loading == Operation.Running) {
                PlaceholderSegments()
            } else {
                Segments("group", state.groups, state.group, label = { it }, onSelect = onGroup, fillWidth = false)
            }
        }
        if (state.groups.isNotEmpty()) {
            IconAction(
                R.drawable.ic_search,
                stringResource(R.string.search),
                onClick = { onSearch(state.categories.firstOrNull { it.key == state.category }) },
                Modifier.rememberFocus("search"),
            )
        }
    }
}

internal val TitleCategory.focusId: String get() = "category/${key.source.value}-${key.id}"

@Composable
private fun Categories(
    state: TitleBrowserUiState,
    onCategory: (TitleCategory) -> Unit,
) {
    if (state.categories.isEmpty() && state.loading == Operation.Running) {
        PlaceholderRows(stringResource(R.string.loading_titles), count = 6, picture = null)
        return
    }
    val list = rememberLazyListState()
    val memory = LocalFocusMemory.current
    LaunchedEffect(state.group) {
        // Opened at one of them, it has to be in view before it can take focus.
        val wanted = if (memory.restoring) state.categories.indexOfFirst { it.focusId == memory.lastId } else 0
        if (wanted >= 0) list.scrollToItem(wanted)
    }
    LazyColumn(
        Modifier.focusRestorer(),
        state = list,
        contentPadding = PaddingValues(bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(state.categories, key = { "${it.key.source.value}-${it.key.id}" }) { category ->
            TvRow(
                title = GroupPrefix.remove(category.name, state.group),
                onClick = { onCategory(category) },
                modifier = Modifier.rememberFocus(category.focusId),
                selected = category.key == state.category,
            )
        }
    }
}
