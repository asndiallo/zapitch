package app.zapitch.tv.ui.live

import androidx.compose.foundation.focusGroup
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.Category
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.Station
import app.zapitch.presentation.browse.ChannelBrowserUiState
import app.zapitch.presentation.browse.StationDetails
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.HintedAction
import app.zapitch.tv.ui.component.PlaceholderRows
import app.zapitch.tv.ui.component.PlaceholderSegments
import app.zapitch.tv.ui.component.PlaceholderTiles
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.StationList
import app.zapitch.tv.ui.component.StationTiles
import app.zapitch.tv.ui.component.StationsBeside
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.LocalFocusMemory
import app.zapitch.tv.ui.shell.rememberFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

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
    corner: LiveCorner? = null,
    details: StationDetails? = null,
    onLook: (Station) -> Unit = {},
) {
    // Tiles use the whole width until a channel plays beside them. They keep to that when it ends: a list never
    // rearranges itself under someone.
    var cornerSeen by remember { mutableStateOf(corner != null) }
    if (corner != null) cornerSeen = true
    val aside = state.view == ChannelView.List || cornerSeen
    val channels = remember { FocusRequester() }
    var inAside by remember { mutableStateOf(false) }
    // What has focus there goes with the picture, so focus returns to the channels first.
    val stop: () -> Unit = {
        if (inAside) channels.requestFocus()
        corner?.onStop?.invoke()
    }
    var presses by remember { mutableIntStateOf(0) }
    StopWhenIdle(corner, { presses }, stop)
    Column(
        Modifier.fillMaxSize().onPreviewKeyEvent {
            presses++
            false
        },
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.loaded && state.groups.isEmpty()) SoftText(stringResource(R.string.no_channels))
        Groups(state, onGroup, onSwitchView)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            CategoryList(state, onCategory, if (aside) 190.dp else 250.dp)
            val play: (Station) -> Unit = { station ->
                state.category?.let { onPlay(ChannelQuery.InCategory(it), station) }
            }
            val loading = stringResource(R.string.loading_channels)
            Box(Modifier.weight(1f).focusRequester(channels).focusGroup()) {
                when {
                    !state.loaded || state.loadingStations -> {
                        if (state.view == ChannelView.Tiles) PlaceholderTiles(loading) else PlaceholderRows(loading)
                    }

                    state.view == ChannelView.List -> {
                        StationList(
                            state.stations,
                            state.category,
                            lastPlayed,
                            play,
                            onToggleFavorite,
                            group = state.group,
                            beside = StationsBeside(corner?.station?.id, onLook),
                        )
                    }

                    else -> {
                        StationTiles(
                            state.stations,
                            state.category,
                            lastPlayed,
                            play,
                            onToggleFavorite,
                            group = state.group,
                            onLook = onLook,
                            minWidth = if (aside) 140.dp else 170.dp,
                        )
                    }
                }
            }
            if (aside) {
                LiveAside(
                    corner,
                    details,
                    state.group,
                    onStop = stop,
                    Modifier.width(270.dp).onFocusChanged { inAside = it.hasFocus },
                )
            }
        }
    }
}

/** Someone who only listens or has left shouldn't hold the provider's connection. Each press starts the wait again. */
@Composable
private fun StopWhenIdle(
    corner: LiveCorner?,
    presses: () -> Int,
    onStop: () -> Unit,
) {
    val stopping by rememberUpdatedState(onStop)
    val idle = corner?.idle ?: return
    LaunchedEffect(idle) {
        snapshotFlow(presses).collectLatest {
            delay(idle)
            stopping()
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
    width: Dp,
) {
    if (!state.loaded) {
        PlaceholderRows(stringResource(R.string.loading_channels), Modifier.width(width), count = 6, picture = null)
        return
    }
    val list = rememberLazyListState()
    val memory = LocalFocusMemory.current
    LaunchedEffect(state.group) { if (!memory.restoring) list.scrollToItem(0) }
    LazyColumn(
        Modifier.width(width).focusRestorer(),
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
