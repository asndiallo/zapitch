package app.zapitch.tv.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.Station
import app.zapitch.presentation.common.StationItem
import app.zapitch.tv.ui.shell.LocalFocusMemory
import app.zapitch.tv.ui.shell.rememberFocus

/**
 * The stations of [StationList] as cards, with what's on and how far through it is. A card is remembered as its row is,
 * so focus comes back to the same station whichever way it was seen.
 */
@Composable
fun StationTiles(
    stations: List<StationItem>,
    listKey: Any?,
    lastPlayed: ChannelKey?,
    onPlay: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    modifier: Modifier = Modifier,
    group: String? = null,
    onLook: (Station) -> Unit = {},
    // Three across beside the categories on a 960 dp wide TV.
    minWidth: Dp = 170.dp,
) {
    val grid = rememberLazyGridState()
    val memory = LocalFocusMemory.current
    val returnIndex = rememberReturnIndex(stations, lastPlayed)
    LaunchedEffect(returnIndex) { if (returnIndex >= 0) grid.scrollToItem(returnIndex) }
    LaunchedEffect(listKey) { if (!memory.restoring) grid.scrollToItem(0) }
    val now = minuteClock()
    LazyVerticalGrid(
        GridCells.Adaptive(minWidth),
        modifier.fillMaxSize().focusRestorer(),
        state = grid,
        // Room for a focused card to grow.
        contentPadding = PaddingValues(start = 6.dp, top = 8.dp, end = 6.dp, bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(stations, key = { stationRowId(it.station) }) { item ->
            val title = GroupPrefix.remove(item.station.name, group)
            TvCard(
                stationCard(item, now, onPlay, onToggleFavorite, title),
                Modifier
                    .rememberFocus(
                        stationRowId(item.station),
                    ).onFocusChanged { if (it.isFocused) onLook(item.station) },
                fill = true,
            )
        }
    }
}
