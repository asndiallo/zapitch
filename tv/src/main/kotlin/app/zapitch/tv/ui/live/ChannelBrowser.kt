package app.zapitch.tv.ui.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.Category
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.Station
import app.zapitch.presentation.browse.ChannelBrowserUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.HintedAction
import app.zapitch.tv.ui.component.PlaceholderRows
import app.zapitch.tv.ui.component.PlaceholderSegments
import app.zapitch.tv.ui.component.PlaceholderTiles
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.StationList
import app.zapitch.tv.ui.component.StationTiles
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
    onSwitchView: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (state.loaded && state.groups.isEmpty()) SoftText(stringResource(R.string.no_channels))
        Groups(state, onGroup, onSwitchView)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            CategoryList(state, onCategory)
            val play = { station: Station -> state.category?.let { onPlay(ChannelQuery.InCategory(it), station) } }
            val loading = stringResource(R.string.loading_channels)
            when {
                !state.loaded || state.loadingStations -> {
                    if (state.view == ChannelView.Tiles) PlaceholderTiles(loading) else PlaceholderRows(loading)
                }

                state.view == ChannelView.List -> {
                    StationList(
                        state.stations,
                        state.category,
                        lastPlayed,
                        { play(it) },
                        onToggleFavorite,
                        group = state.group,
                    )
                }

                else -> {
                    StationTiles(
                        state.stations,
                        state.category,
                        lastPlayed,
                        { play(it) },
                        onToggleFavorite,
                        group = state.group,
                    )
                }
            }
        }
    }
}

/** The countries, and at their end the way to see channels as a list or as tiles. */
@Composable
private fun Groups(
    state: ChannelBrowserUiState,
    onGroup: (String) -> Unit,
    onSwitchView: () -> Unit,
) {
    var hint by remember { mutableStateOf<String?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if (state.loaded) {
                Segments("group", state.groups, state.group, label = { it }, onSelect = onGroup)
            } else {
                PlaceholderSegments()
            }
        }
        hint?.let { SoftText(it) }
        if (state.groups.isNotEmpty()) {
            val tiles = state.view == ChannelView.Tiles
            HintedAction(
                if (tiles) R.drawable.ic_view_list else R.drawable.ic_grid_view,
                stringResource(if (tiles) R.string.show_as_list else R.string.show_as_tiles),
                onSwitchView,
                onHint = { hint = it },
            )
        }
    }
}

@Composable
private fun CategoryList(
    state: ChannelBrowserUiState,
    onCategory: (Category) -> Unit,
) {
    if (!state.loaded) {
        PlaceholderRows(stringResource(R.string.loading_channels), Modifier.width(250.dp), count = 6, picture = null)
        return
    }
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
