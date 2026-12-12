package app.zapitch.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.Station
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.guide.NowNext
import app.zapitch.tv.R
import app.zapitch.tv.player.ondemand.ProgressLine
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.component.LoadingRing
import app.zapitch.tv.ui.component.Logo
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.component.message
import app.zapitch.tv.ui.component.qualityLabel
import app.zapitch.tv.ui.component.timeRange
import app.zapitch.tv.ui.ondemand.clock

private val scrim = Color.Black.copy(alpha = 0.75f)

@Composable
internal fun PlaybackStatusMessage(
    status: PlaybackStatus,
    error: UiError?,
    modifier: Modifier = Modifier,
) {
    val failure = error?.message ?: (status as? PlaybackStatus.Failed)?.failure?.message
    if (failure == null) {
        Waiting(status, modifier)
        return
    }
    Row(
        modifier.background(scrim, RoundedCornerShape(16.dp)).padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // OK tries again.
        val label = stringResource(R.string.try_again)
        Icon(painterResource(R.drawable.ic_retry), label, Modifier.size(32.dp), tint = Color.White)
        Text(stringResource(failure), color = Color.White, style = MaterialTheme.typography.titleMedium)
    }
}

/** A ring while a stream starts, as streaming apps show, and what's happening when it's more than loading. */
@Composable
private fun Waiting(
    status: PlaybackStatus,
    modifier: Modifier,
) {
    val reconnecting =
        (status as? PlaybackStatus.Reconnecting)?.let {
            stringResource(R.string.player_reconnecting, it.attempt)
        }
    if (status != PlaybackStatus.Loading && reconnecting == null) return
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LoadingRing(if (reconnecting == null) stringResource(R.string.player_loading) else null)
        reconnecting?.let {
            Text(it, color = Color.White, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** What everyone uses, and More for the rest, so the picture stays the point. */
@Composable
internal fun LiveControls(
    station: Station,
    playing: Channel,
    favorite: Boolean,
    guide: NowNext,
    starFocus: FocusRequester,
    listFocus: FocusRequester,
    onChannels: () -> Unit,
    onToggleFavorite: () -> Unit,
    moreFocus: FocusRequester,
    onMore: () -> Unit,
    /** Its number among the favorites, if it's one. */
    number: Int? = null,
    pause: LivePauseControls = LivePauseControls(),
) = PlayerFrame(
    top = { StationTitle(station, playing, number) },
    bottom = {
        Showing(guide)
        if (pause.behind) {
            Text(stringResource(R.string.behind_live, clock(pause.behindMillis)), color = Color.LightGray)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
        ) {
            // Live goes once it's pressed, so focus moves to its neighbour first.
            val playFocus = remember { FocusRequester() }
            if (pause.state.available) {
                val paused = pause.state.paused
                // One button throughout, so it keeps focus as it changes.
                IconAction(
                    if (paused) R.drawable.ic_play else R.drawable.ic_pause,
                    stringResource(if (paused) R.string.play else R.string.pause),
                    pause.onPlayPause,
                    Modifier.focusRequester(playFocus),
                )
            }
            if (pause.behind) {
                IconAction(R.drawable.ic_live, stringResource(R.string.go_live), {
                    playFocus.requestFocus()
                    pause.onLive()
                })
            }
            IconAction(
                R.drawable.ic_list,
                stringResource(R.string.channels),
                onChannels,
                Modifier.focusRequester(listFocus),
            )
            IconAction(
                if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline,
                stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite),
                onToggleFavorite,
                Modifier.focusRequester(starFocus),
            )
            IconAction(R.drawable.ic_more, stringResource(R.string.more), onMore, Modifier.focusRequester(moreFocus))
        }
    },
)

/** What More lists for a live channel. Each is there only when it can be done. */
@Composable
internal fun liveMore(
    station: Station,
    playing: Channel,
    guide: NowNext,
    /** The channel watched before, if any. */
    last: Station?,
    onLastChannel: () -> Unit,
    /** Null when the channel isn't recorded. */
    onCatchUp: (() -> Unit)?,
    /** Null when there are no favorites to go to. */
    onNumbers: (() -> Unit)?,
    /** Null when there's nothing to choose between. */
    onTracks: (() -> Unit)?,
    onQuality: (Channel) -> Unit,
    video: VideoOptions,
    sleep: Sleep,
): List<MoreEntry> =
    buildList {
        last?.let {
            add(MoreEntry.Action(R.drawable.ic_swap, stringResource(R.string.back_to_channel, it.name), onLastChannel))
        }
        onCatchUp?.let { add(MoreEntry.Action(R.drawable.ic_history, stringResource(R.string.catch_up), it)) }
        onNumbers?.let { add(MoreEntry.Action(R.drawable.ic_dialpad, stringResource(R.string.favorite_number), it)) }
        onTracks?.let {
            add(
                MoreEntry.Action(R.drawable.ic_subtitles, stringResource(R.string.audio_and_subtitles), it),
            )
        }
        add(pictureEntry(video))
        add(sleepEntry(sleep) { guide.now?.endMillis })
        if (station.variants.size > 1) {
            add(MoreEntry.Heading(stringResource(R.string.quality)))
            station.variants.forEach { variant ->
                add(MoreEntry.Choice(qualityLabel(variant), variant.key == playing.key) { onQuality(variant) })
            }
        }
    }

@Composable
private fun StationTitle(
    station: Station,
    playing: Channel,
    number: Int?,
) = Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
    Column {
        ZapIcon(R.drawable.ic_up)
        ZapIcon(R.drawable.ic_down)
    }
    number?.let { Text("$it", color = Color.White, style = MaterialTheme.typography.headlineMedium) }
    Logo(playing.logoUrl ?: station.preferred.logoUrl, 56.dp)
    Text(
        station.name,
        Modifier.weight(1f),
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.headlineMedium,
    )
}

@Composable
private fun Showing(guide: NowNext) {
    guide.now?.let { programme ->
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                programme.title,
                Modifier.weight(1f, fill = false),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(timeRange(programme), color = Color.LightGray, maxLines = 1)
        }
        // Shown for seconds at a time, so it needn't move.
        ProgressLine(
            remember(programme) { programme.fraction(System.currentTimeMillis()) },
            color = MaterialTheme.colorScheme.primary,
        )
    }
    guide.next?.let {
        Text(
            stringResource(R.string.next_programme, clockTime(it.startMillis), it.title),
            color = Color.LightGray,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Says which way changes channel. */
@Composable
private fun ZapIcon(icon: Int) =
    Icon(painterResource(icon), contentDescription = null, Modifier.size(22.dp), Color.White)

private val PlaybackFailure.message: Int
    get() =
        when (this) {
            PlaybackFailure.Refused -> R.string.failure_refused
            PlaybackFailure.NotFound -> R.string.failure_not_found
            PlaybackFailure.ServerError -> R.string.failure_server
            PlaybackFailure.Interrupted -> R.string.failure_interrupted
            PlaybackFailure.Unplayable -> R.string.failure_unplayable
            PlaybackFailure.NotVideo -> R.string.failure_not_video
        }
