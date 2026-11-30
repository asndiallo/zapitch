package app.zapitch.tv.player.ondemand

import android.text.format.DateUtils
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.zapitch.presentation.ondemand.WatchUiState
import app.zapitch.tv.R
import app.zapitch.tv.player.onOk
import app.zapitch.tv.ui.component.IconAction
import app.zapitch.tv.ui.ondemand.episodeCode
import app.zapitch.tv.ui.ondemand.episodeTitle
import app.zapitch.tv.ui.theme.screenMargin

/** The controls that focus can be sent to. */
internal enum class WatchControl { Position, Play, Next, Tracks }

internal class WatchActions(
    val onRestart: () -> Unit,
    val onSkip: (forward: Boolean, repeats: Int) -> Unit,
    val onPlayPause: () -> Unit,
    val onRetry: () -> Unit,
    val onNext: () -> Unit,
    val onTracks: () -> Unit,
    val onHide: () -> Unit,
    val onNextFocused: (Boolean) -> Unit,
)

/** What the controls show about playback. */
internal data class WatchProgress(
    val positionMillis: Long,
    val durationMillis: Long,
    val paused: Boolean,
    val failed: Boolean,
    val tracks: PlayerTracks,
)

@Composable
internal fun WatchControls(
    state: WatchUiState,
    progress: WatchProgress,
    actions: WatchActions,
    focus: Map<WatchControl, FocusRequester>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.75f)).screenMargin(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(state.name, color = Color.White, style = MaterialTheme.typography.headlineSmall)
        state.episode?.let { Text(episodeTitle(it), color = Color.White) }
        if (progress.tracks.audioUnsupported) {
            Text(stringResource(R.string.audio_unsupported), color = MaterialTheme.colorScheme.error)
        }
        Position(progress, actions, Modifier.focusRequester(focus.getValue(WatchControl.Position)))
        Buttons(state, progress, actions, focus)
    }
}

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
        ProgressLine(
            if (duration > 0) progress.positionMillis.toFloat() / duration else 0f,
            Modifier.weight(1f),
            thick = focused,
        )
        Text(clock(duration), color = Color.White)
    }
}

@Composable
private fun Buttons(
    state: WatchUiState,
    progress: WatchProgress,
    actions: WatchActions,
    focus: Map<WatchControl, FocusRequester>,
) {
    val play = focus.getValue(WatchControl.Play)
    Row(
        // Full width, so moving down from anywhere on the line above finds the row.
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .focusRestorer(play)
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
    ) {
        IconAction(R.drawable.ic_restart, stringResource(R.string.start_over), actions.onRestart)
        IconAction(R.drawable.ic_back_10, stringResource(R.string.back_10), { actions.onSkip(false, 0) })
        PlayPause(progress, actions, Modifier.focusRequester(play))
        IconAction(R.drawable.ic_forward_10, stringResource(R.string.forward_10), { actions.onSkip(true, 0) })
        state.next?.let {
            IconAction(
                R.drawable.ic_next,
                stringResource(R.string.next_episode_is, episodeCode(it.season, it.number)),
                actions.onNext,
                Modifier
                    .focusRequester(focus.getValue(WatchControl.Next))
                    .onFocusChanged { state -> actions.onNextFocused(state.isFocused) },
            )
        }
        if (progress.tracks.offersChoice) {
            IconAction(
                R.drawable.ic_subtitles,
                stringResource(R.string.audio_and_subtitles),
                actions.onTracks,
                Modifier.focusRequester(focus.getValue(WatchControl.Tracks)),
            )
        }
    }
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
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(if (thick) 12.dp else 5.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.3f)),
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(Color.White))
    }
}

private fun clock(millis: Long): String = DateUtils.formatElapsedTime(millis / DateUtils.SECOND_IN_MILLIS)
