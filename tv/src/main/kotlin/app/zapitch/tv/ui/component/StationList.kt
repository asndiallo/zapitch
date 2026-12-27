package app.zapitch.tv.ui.component

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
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

/** For a list with a panel beside it, which says the rest: rows show how far through it is what's on. */
class StationsBeside(
    /** The [Station.id] of the one playing beside the list. */
    val playing: String?,
    val onLook: (Station) -> Unit,
)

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
    move: StationMove? = null,
    beside: StationsBeside? = null,
) {
    val now = if (beside != null) minuteClock() else 0L
    val state = rememberLazyListState()
    val memory = LocalFocusMemory.current
    val returnIndex = rememberReturnIndex(stations, lastPlayed)
    LaunchedEffect(returnIndex) { if (returnIndex >= 0) state.scrollToItem(returnIndex) }
    LaunchedEffect(listKey) { if (!memory.restoring) state.scrollToItem(0) }
    LazyColumn(
        modifier.fillMaxSize().focusRestorer(),
        state = state,
        contentPadding = PaddingValues(bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        stationRows(stations, onPlay, onToggleFavorite, group, move, beside, now)
    }
}

/**
 * Coming back from the player, the channel zapped to may not be the one that was opened: where it is, or -1. Decided
 * before the stations are shown, so the old one doesn't take focus first.
 */
@Composable
internal fun rememberReturnIndex(
    stations: List<StationItem>,
    lastPlayed: ChannelKey?,
): Int {
    val memory = LocalFocusMemory.current
    return remember(stations.isNotEmpty()) {
        stations
            .indexOfFirst { item -> memory.restoring && lastPlayed != null && lastPlayed in item.station }
            .also { if (it >= 0) memory.redirect(stationRowId(stations[it].station)) }
    }
}

/** Rows for a list that also shows other things. */
fun LazyListScope.stationRows(
    stations: List<StationItem>,
    onPlay: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    group: String? = null,
    move: StationMove? = null,
    beside: StationsBeside? = null,
    now: Long = 0L,
) {
    items(stations, key = { stationRowId(it.station) }) { item ->
        val favorite = if (item.favorite) stringResource(R.string.favorite_mark) else null
        val playing = beside != null && beside.playing == item.station.id
        val picked = move != null && move.picked == item.station.id
        TvRow(
            title = GroupPrefix.remove(item.station.name, group),
            onClick = {
                if (move == null) onPlay(item.station) else move.onPick(item.station.takeUnless { picked })
            },
            modifier =
                Modifier
                    .rememberFocus(stationRowId(item.station))
                    .onFocusChanged { if (it.isFocused) beside?.onLook(item.station) }
                    .then(if (picked) Modifier.movedBy(item.station, move) else Modifier)
                    .then(if (move != null) Modifier.animateItem() else Modifier),
            selected = picked,
            detail =
                listOfNotNull(
                    if (beside == null) qualitySummary(item.station) else null,
                    if (playing) stringResource(R.string.playing) else null,
                    favorite,
                ).joinToString("   ").ifEmpty { null },
            supporting = item.now?.title,
            progress = if (beside != null) item.now?.fraction(now) else null,
            mark =
                when {
                    beside == null -> item.station.recorded()?.let { R.drawable.ic_history }
                    playing -> R.drawable.ic_live
                    else -> null
                },
            onLongClick = { onToggleFavorite(item.station) }.takeIf { move == null },
            leading = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Wide enough for three digits, so names line up.
                    item.number?.let { Text("$it", Modifier.width(36.dp), textAlign = TextAlign.End) }
                    AsyncImage(item.station.preferred.logoUrl, contentDescription = null, Modifier.size(32.dp))
                }
            },
        )
    }
}

/** Up and down move the picked row instead of focus, which stays on it. */
private fun Modifier.movedBy(
    station: Station,
    move: StationMove?,
): Modifier =
    onPreviewKeyEvent { event ->
        val key = event.nativeKeyEvent
        val up =
            when (key.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> true
                KeyEvent.KEYCODE_DPAD_DOWN -> false
                else -> return@onPreviewKeyEvent false
            }
        if (key.action == KeyEvent.ACTION_DOWN) move?.onMove(station, up)
        true
    }
