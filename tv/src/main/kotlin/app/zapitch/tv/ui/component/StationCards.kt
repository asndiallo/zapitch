package app.zapitch.tv.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.zapitch.domain.model.Station
import app.zapitch.presentation.common.StationItem
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private const val MILLIS_PER_MINUTE = 60_000L

/** The time now, a new value each minute, for what's on now to move along. */
@Composable
internal fun minuteClock(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay((MILLIS_PER_MINUTE - value % MILLIS_PER_MINUTE).milliseconds)
            value = System.currentTimeMillis()
        }
    }
    return now
}

/** What's on and how far through it, or the station's qualities while the guide doesn't know. */
@Composable
internal fun stationCard(
    item: StationItem,
    now: Long,
    onPlay: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    title: String = item.station.name,
) = CardItem(
    item.station.id,
    title,
    item.now?.title ?: qualitySummary(item.station).orEmpty(),
    onClick = { onPlay(item.station) },
    onLongClick = { onToggleFavorite(item.station) },
    logoUrl = item.station.preferred.logoUrl,
    progress = item.now?.fraction(now),
)
