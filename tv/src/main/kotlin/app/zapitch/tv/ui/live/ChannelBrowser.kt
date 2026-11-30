package app.zapitch.tv.ui.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.Category
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.Station
import app.zapitch.presentation.browse.ChannelBrowserUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.StationList
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.LocalFocusMemory
import app.zapitch.tv.ui.shell.rememberFocus

/** Country, then category, then channel. */
@Composable
fun ChannelBrowser(
    state: ChannelBrowserUiState,
    lastPlayed: ChannelKey?,
    onGroup: (String) -> Unit,
    onCategory: (Category) -> Unit,
    onPlay: (ChannelQuery, Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (state.loaded && state.groups.isEmpty()) SoftText(stringResource(R.string.no_channels))
        Segments("group", state.groups, state.group, label = { it }, onSelect = onGroup)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            CategoryList(state, onCategory)
            StationList(
                stations = state.stations,
                listKey = state.category,
                lastPlayed = lastPlayed,
                onPlay = { station -> state.category?.let { onPlay(ChannelQuery.InCategory(it), station) } },
                onToggleFavorite = onToggleFavorite,
                group = state.group,
            )
        }
    }
}

@Composable
private fun CategoryList(
    state: ChannelBrowserUiState,
    onCategory: (Category) -> Unit,
) {
    val list = rememberLazyListState()
    val memory = LocalFocusMemory.current
    LaunchedEffect(state.group) { if (!memory.restoring) list.scrollToItem(0) }
    LazyColumn(
        Modifier.width(250.dp).focusRestorer(),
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
