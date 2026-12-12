package app.zapitch.tv.player.ondemand

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.domain.playback.MediaTracks
import app.zapitch.presentation.ondemand.WatchUiState
import app.zapitch.tv.R
import app.zapitch.tv.player.MoreEntry
import app.zapitch.tv.player.PlayerFrame
import app.zapitch.tv.player.Sleep
import app.zapitch.tv.player.VideoOptions
import app.zapitch.tv.player.onOk
import app.zapitch.tv.player.pictureEntry
import app.zapitch.tv.player.sleepEntry
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.ondemand.clock
import app.zapitch.tv.ui.ondemand.episodeCode
import app.zapitch.tv.ui.ondemand.episodeTitle

/** The controls that focus can be sent to. */
internal enum class WatchControl { Position, Play, More }

internal class WatchActions(
    val onSkip: (forward: Boolean, repeats: Int) -> Unit,
    val onPlayPause: () -> Unit,
    val onRetry: () -> Unit,
    val onNext: () -> Unit,
    val onMore: () -> Unit,
    val onHide: () -> Unit,
)

/** What the controls show about playback. */
internal data class WatchProgress(
    val positionMillis: Long,
    val durationMillis: Long,
    val paused: Boolean,
    val failed: Boolean,
    val tracks: MediaTracks,
)

@Composable
internal fun WatchControls(
    state: WatchUiState,
    progress: WatchProgress,
    actions: WatchActions,
    focus: Map<WatchControl, FocusRequester>,
    /** Where focus is being sent. */
    landing: WatchControl,
) = PlayerFrame(
    top = {
        TitleLine(state.name, MaterialTheme.typography.headlineMedium)
        state.episode?.let { TitleLine(episodeTitle(it), MaterialTheme.typography.titleMedium) }
        if (progress.tracks.audioUnsupported) {
            Text(stringResource(R.string.audio_unsupported), color = MaterialTheme.colorScheme.error)
        }
    },
    bottom = {
        Position(progress, actions, Modifier.focusRequester(focus.getValue(WatchControl.Position)))
        Buttons(state, progress, actions, focus, landing)
    },
)

@Composable
private fun TitleLine(
    text: String,
    style: TextStyle,
) = Text(text, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)

@Composable
private fun Position(
    progress: WatchProgress,
    actions: WatchActions,
    modifier: Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val label = stringResource(R.string.position)
    val duration = progress.durationMillis
    Row(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .onFocusChanged { focused = it.isFocused }
            .onOk(actions.onPlayPause)
            .onPreviewKeyEvent { event ->
                val key = event.nativeKeyEvent
                val forward = key.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                when {
                    key.keyCode == KeyEvent.KEYCODE_DPAD_UP -> {
                        if (key.action == KeyEvent.ACTION_DOWN) actions.onHide()
                        true
                    }

                    forward || key.keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (key.action == KeyEvent.ACTION_DOWN) actions.onSkip(forward, key.repeatCount)
                        true
                    }

                    else -> {
                        false
                    }
                }
            }.semantics { contentDescription = label }
            .focusable(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(clock(progress.positionMillis), color = Color.White)
        Timeline(
            if (duration > 0) progress.positionMillis.toFloat() / duration else 0f,
            focused,
            Modifier.weight(1f),
        )
        // A stream that doesn't say how long it is has no time left to show.
        if (duration > 0) Text(remainingClock(progress.positionMillis, duration), color = Color.White)
    }
}

/** Lime is how far it got. White, like everywhere, is focus. */
@Composable
private fun Timeline(
    fraction: Float,
    focused: Boolean,
    modifier: Modifier,
) {
    val played = MaterialTheme.colorScheme.primary
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        ProgressLine(fraction, thick = focused, color = played)
        Box(
            Modifier
                .align(BiasAlignment(fraction.coerceIn(0f, 1f) * 2 - 1, 0f))
                .size(if (focused) 24.dp else 14.dp)
                .background(if (focused) Color.White else played, CircleShape),
        )
    }
}

@Composable
private fun Buttons(
    state: WatchUiState,
    progress: WatchProgress,
    actions: WatchActions,
    focus: Map<WatchControl, FocusRequester>,
    landing: WatchControl,
) {
    val play = focus.getValue(WatchControl.Play)
    // The row forgets its last button while a panel hides it, so on its return focus goes where it was sent.
    val fallback = if (landing == WatchControl.Position) play else focus.getValue(landing)
    Row(
        // Full width, so moving down from anywhere on the line above finds the row.
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .focusRestorer(fallback)
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
    ) {
        IconAction(R.drawable.ic_back_10, stringResource(R.string.back_10), { actions.onSkip(false, 0) })
        PlayPause(progress, actions, Modifier.focusRequester(play))
        IconAction(R.drawable.ic_forward_10, stringResource(R.string.forward_10), { actions.onSkip(true, 0) })
        state.next?.let {
            IconAction(
                R.drawable.ic_next,
                stringResource(R.string.next_episode_is, episodeCode(it.season, it.number)),
                actions.onNext,
            )
        }
        IconAction(
            R.drawable.ic_more,
            stringResource(R.string.more),
            actions.onMore,
            Modifier.focusRequester(focus.getValue(WatchControl.More)),
        )
    }
}

/** What More lists for a title. Each is there only when it can be done. */
@Composable
internal fun watchMore(
    state: WatchUiState,
    progress: WatchProgress,
    onRestart: () -> Unit,
    onEpisodes: () -> Unit,
    onTracks: () -> Unit,
    video: VideoOptions,
    sleep: Sleep,
): List<MoreEntry> =
    buildList {
        add(MoreEntry.Action(R.drawable.ic_restart, stringResource(R.string.start_over), onRestart))
        if (state.episode != null && state.seasons.isNotEmpty()) {
            add(MoreEntry.Action(R.drawable.ic_shows, stringResource(R.string.episodes), onEpisodes))
        }
        if (progress.tracks.offersChoice) {
            add(MoreEntry.Action(R.drawable.ic_subtitles, stringResource(R.string.audio_and_subtitles), onTracks))
        }
        add(pictureEntry(video))
        add(
            sleepEntry(sleep) {
                // The end of the title, when its length is known.
                (progress.durationMillis - progress.positionMillis)
                    .takeIf { progress.durationMillis > 0 && it > 0 }
                    ?.let { System.currentTimeMillis() + it }
            },
        )
    }

@Composable
private fun PlayPause(
    progress: WatchProgress,
    actions: WatchActions,
    modifier: Modifier,
) {
    val (icon, label, onClick) =
        when {
            progress.failed -> Triple(R.drawable.ic_retry, R.string.try_again, actions.onRetry)
            progress.paused -> Triple(R.drawable.ic_play, R.string.play, actions.onPlayPause)
            else -> Triple(R.drawable.ic_pause, R.string.pause, actions.onPlayPause)
        }
    // One button throughout, so it keeps focus as it changes.
    IconAction(icon, stringResource(label), onClick, modifier)
}

@Composable
internal fun ProgressLine(
    fraction: Float,
    modifier: Modifier = Modifier,
    thick: Boolean = false,
    color: Color = Color.White,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(if (thick) 12.dp else 5.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.3f)),
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(color))
    }
}

internal fun remainingClock(
    positionMillis: Long,
    durationMillis: Long,
): String = "-" + clock((durationMillis - positionMillis).coerceAtLeast(0))
