package app.zapitch.tv.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.zapitch.domain.model.Station
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.player.ChannelStrip
import app.zapitch.tv.R
import app.zapitch.tv.player.ondemand.ProgressLine
import app.zapitch.tv.ui.component.Logo
import app.zapitch.tv.ui.component.SectionTitle
import kotlinx.coroutines.flow.Flow

/**
 * The favorites, or recent channels, below the live controls, with what's on each. [strip] is only read while this is
 * shown, so nothing is looked up in the guide while someone just watches.
 */
@Composable
internal fun LiveStrip(
    strip: Flow<ChannelStrip>,
    playing: Station,
    onChoose: (Station, among: List<Station>) -> Unit,
) {
    val shown = strip.collectAsStateWithLifecycle(initialValue = null).value ?: return
    // What's playing alone is nothing to switch to.
    if (shown.stations.none { it.station.id != playing.id }) return
    val start = remember { shown.stations.indexOfFirst { it.station.id == playing.id }.coerceAtLeast(0) }
    val first = remember { FocusRequester() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(if (shown.favorites) R.string.favorites else R.string.recent))
        LazyRow(
            Modifier.focusRestorer(first),
            state = rememberLazyListState(start),
            // Room for a focused card to grow.
            contentPadding = PaddingValues(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(shown.stations, key = { it.station.id }) { item ->
                StripCard(
                    item,
                    playing = item.station.id == playing.id,
                    onClick = { onChoose(item.station, shown.stations.map { it.station }) },
                    if (item.station.id == shown.stations[start.coerceAtMost(shown.stations.lastIndex)].station.id) {
                        Modifier.focusRequester(first)
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}

@Composable
private fun StripCard(
    item: StationItem,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.width(204.dp).height(64.dp).onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(MaterialTheme.shapes.medium),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (playing) scheme.secondaryContainer else scheme.surfaceVariant,
                contentColor = scheme.onSurface,
                focusedContainerColor = scheme.inverseSurface,
                focusedContentColor = scheme.inverseOnSurface,
            ),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Logo(item.station.preferred.logoUrl, 36.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    item.station.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
                item.now?.let { programme ->
                    Text(
                        programme.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    // Shown for seconds at a time, so it needn't move. The accent would vanish on a focused card.
                    ProgressLine(
                        remember(programme) { programme.fraction(System.currentTimeMillis()) },
                        Modifier.padding(top = 2.dp),
                        color = if (focused) LocalContentColor.current else scheme.primary,
                    )
                }
            }
        }
    }
}
