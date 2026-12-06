package app.zapitch.tv.ui.ondemand

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategory
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.ondemand.TitleBrowserUiState
import app.zapitch.tv.R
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

/** Language, then category, then posters. */
@Composable
fun TitleBrowser(
    title: String,
    state: TitleBrowserUiState,
    onGroup: (String) -> Unit,
    onCategory: (TitleCategory) -> Unit,
    onOpen: (Title) -> Unit,
    onSearch: (TitleCategory) -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PlaceTitle(title)
        if (state.loading == Operation.Done && state.groups.isEmpty()) SoftText(stringResource(R.string.no_titles))
        if (state.groups.isEmpty() && state.loading == Operation.Running) {
            PlaceholderSegments()
        } else {
            Segments("group", state.groups, state.group, label = { it }, onSelect = onGroup)
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.width(220.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SearchRow(state, onSearch)
                Categories(state, onCategory)
            }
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

/** Above the categories rather than among them, so it stays in view. */
@Composable
private fun SearchRow(
    state: TitleBrowserUiState,
    onSearch: (TitleCategory) -> Unit,
) {
    val category = state.categories.firstOrNull { it.key == state.category } ?: return
    TvRow(
        title = stringResource(R.string.search),
        onClick = { onSearch(category) },
        modifier = Modifier.rememberFocus("search"),
        leading = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, Modifier.size(24.dp)) },
    )
}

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
    LaunchedEffect(state.group) { if (!memory.restoring) list.scrollToItem(0) }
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
                modifier = Modifier.rememberFocus("category/${category.key.source.value}-${category.key.id}"),
                selected = category.key == state.category,
            )
        }
    }
}
