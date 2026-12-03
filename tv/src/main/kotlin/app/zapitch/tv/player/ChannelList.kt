package app.zapitch.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zapitch.domain.model.Station
import app.zapitch.presentation.common.StationItem
import app.zapitch.tv.ui.component.stationRowId
import app.zapitch.tv.ui.component.stationRows
import app.zapitch.tv.ui.shell.FocusMemory
import app.zapitch.tv.ui.shell.LocalFocusMemory
import kotlinx.coroutines.flow.Flow

private val panel = Color.Black.copy(alpha = 0.85f)

/**
 * The list being zapped through, beside the picture, with what's on each channel. [channels] is only read while this
 * is shown, so the guide isn't read for the whole list while someone just watches.
 */
@Composable
internal fun ChannelList(
    channels: Flow<List<StationItem>>,
    playing: Station,
    onChoose: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items by channels.collectAsStateWithLifecycle(initialValue = null)
    val list = items ?: return
    val start = remember { list.indexOfFirst { it.station.id == playing.id }.coerceAtLeast(0) }
    // Focus starts on the channel playing, as it would coming back to a list.
    val memory = remember { FocusMemory(stationRowId(list[start].station)) }
    CompositionLocalProvider(LocalFocusMemory provides memory) {
        LazyColumn(
            modifier.fillMaxHeight().background(panel).focusRestorer(),
            state = rememberLazyListState(start),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 27.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            stationRows(list, onChoose, onToggleFavorite)
        }
    }
}
