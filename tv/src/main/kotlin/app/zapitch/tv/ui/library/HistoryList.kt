package app.zapitch.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.TitleKey
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.library.LibraryUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.RemoveAction
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.qualitySummary
import app.zapitch.tv.ui.ondemand.episodeCode
import app.zapitch.tv.ui.ondemand.focusId
import app.zapitch.tv.ui.shell.rememberFocus
import coil3.compose.AsyncImage

/** What was watched, each with a button that removes it. */
@Composable
internal fun HistoryList(
    state: LibraryUiState,
    onPlay: (Station) -> Unit,
    onTitle: (TitleKey) -> Unit,
    onForgetStation: (Station) -> Unit,
    onForgetTitle: (TitleKey) -> Unit,
) {
    val lastIndex = state.watched.size + state.stations.size - 1
    LazyColumn(
        Modifier.fillMaxSize().focusRestorer(),
        contentPadding = PaddingValues(bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (state.watched.isNotEmpty()) {
            item("titles") { SoftText(stringResource(R.string.movies_and_shows)) }
        }
        itemsIndexed(state.watched, key = { _, it -> it.playable.title.focusId }) { index, item ->
            TitleRow(item, index == lastIndex, onTitle, onForgetTitle)
        }
        if (state.stations.isNotEmpty()) {
            item("channels") { SoftText(stringResource(R.string.channels)) }
        }
        itemsIndexed(state.stations, key = { _, it -> "station/${it.station.id}" }) { index, item ->
            StationRow(item, state.watched.size + index == lastIndex, onPlay, onForgetStation)
        }
    }
}

@Composable
private fun TitleRow(
    item: ContinueItem,
    last: Boolean,
    onOpen: (TitleKey) -> Unit,
    onForget: (TitleKey) -> Unit,
) {
    val season = item.season
    val number = item.number
    val title = item.playable.title
    HistoryRow(
        id = title.focusId,
        name = item.name,
        detail = if (season != null && number != null) episodeCode(season, number) else null,
        last = last,
        onClick = { onOpen(title) },
        onForget = { onForget(title) },
    ) { AsyncImage(item.posterUrl, contentDescription = null, Modifier.size(width = 32.dp, height = 46.dp)) }
}

@Composable
private fun StationRow(
    item: StationItem,
    last: Boolean,
    onPlay: (Station) -> Unit,
    onForget: (Station) -> Unit,
) {
    val favorite = if (item.favorite) stringResource(R.string.favorite_mark) else null
    HistoryRow(
        id = "station/${item.station.id}",
        name = item.station.name,
        detail = listOfNotNull(qualitySummary(item.station), favorite).joinToString("   ").ifEmpty { null },
        last = last,
        onClick = { onPlay(item.station) },
        onForget = { onForget(item.station) },
    ) { AsyncImage(item.station.preferred.logoUrl, contentDescription = null, Modifier.size(32.dp)) }
}

@Composable
private fun HistoryRow(
    id: String,
    name: String,
    detail: String?,
    last: Boolean,
    onClick: () -> Unit,
    onForget: () -> Unit,
    leading: @Composable BoxScope.() -> Unit,
) {
    var hint by remember { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            TvRow(name, onClick, Modifier.rememberFocus(id), detail = hint ?: detail, leading = leading)
        }
        RemoveAction(
            label = stringResource(R.string.remove),
            onRemove = {
                // To the next one's button before this one goes, so several can be removed in a row.
                focus.moveFocus(if (last) FocusDirection.Up else FocusDirection.Down)
                onForget()
            },
            modifier = Modifier.rememberFocus("$id/remove"),
            onHint = { hint = it },
        )
    }
}
