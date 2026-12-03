package app.zapitch.tv.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.Station
import app.zapitch.presentation.catchup.recorded
import app.zapitch.presentation.common.StationItem
import app.zapitch.tv.R
import app.zapitch.tv.ui.shell.LocalFocusMemory
import app.zapitch.tv.ui.shell.rememberFocus
import coil3.compose.AsyncImage

private const val ID = "station"

/** What a station's row is remembered by, to bring focus back to it. */
fun stationRowId(station: Station): String = "$ID/${station.id}"

/** [group] is a country the screen already shows. [listKey] says which list this is, so another one starts at its top. */
@Composable
fun StationList(
    stations: List<StationItem>,
    listKey: Any?,
    lastPlayed: ChannelKey?,
    onPlay: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    modifier: Modifier = Modifier,
    group: String? = null,
) {
    val state = rememberLazyListState()
    val memory = LocalFocusMemory.current
    // Coming back from the player, the channel zapped to may not be the one that was opened. Decided before the rows
    // are shown, so the old one doesn't take focus first.
    val returnIndex =
        remember(stations.isNotEmpty()) {
            stations
                .indexOfFirst { item -> memory.restoring && lastPlayed != null && lastPlayed in item.station }
                .also { if (it >= 0) memory.redirect(stationRowId(stations[it].station)) }
        }
    LaunchedEffect(returnIndex) { if (returnIndex >= 0) state.scrollToItem(returnIndex) }
    LaunchedEffect(listKey) { if (!memory.restoring) state.scrollToItem(0) }
    LazyColumn(
        modifier.fillMaxSize().focusRestorer(),
        state = state,
        contentPadding = PaddingValues(bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        stationRows(stations, onPlay, onToggleFavorite, group)
    }
}

/** Rows for a list that also shows other things. */
fun LazyListScope.stationRows(
    stations: List<StationItem>,
    onPlay: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    group: String? = null,
) {
    items(stations, key = { stationRowId(it.station) }) { item ->
        val favorite = if (item.favorite) stringResource(R.string.favorite_mark) else null
        TvRow(
            title = GroupPrefix.remove(item.station.name, group),
            onClick = { onPlay(item.station) },
            modifier = Modifier.rememberFocus(stationRowId(item.station)),
            detail =
                listOfNotNull(
                    qualitySummary(item.station),
                    favorite,
                ).joinToString("   ").ifEmpty { null },
            supporting = item.now?.title,
            mark = item.station.recorded()?.let { R.drawable.ic_history },
            onLongClick = { onToggleFavorite(item.station) },
            leading = { AsyncImage(item.station.preferred.logoUrl, contentDescription = null, Modifier.size(32.dp)) },
        )
    }
}
