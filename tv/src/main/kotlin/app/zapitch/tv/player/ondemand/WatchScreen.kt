package app.zapitch.tv.player.ondemand

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zapitch.presentation.ondemand.UpNext
import app.zapitch.presentation.ondemand.WatchUiState
import app.zapitch.tv.player.PlaybackStatus
import app.zapitch.tv.player.PlaybackStatusMessage
import app.zapitch.tv.player.VideoSurface
import app.zapitch.tv.player.onOk
import kotlinx.coroutines.delay

private const val CONTROLS_MILLIS = 8_000L
private const val RECORD_MILLIS = 10_000L
private const val TICK_MILLIS = 500L
private const val SEEK_SETTLE_MILLIS = 400L

@Composable
fun WatchScreen(
    state: WatchUiState,
    onProgress: (positionMillis: Long, durationMillis: Long) -> Unit,
    onEnded: () -> Unit,
    onNext: () -> Unit,
    onReload: () -> Unit,
    onExit: () -> Unit,
) {
    val player = rememberOnDemandPlayer(onReload, onEnded, onProgress)
    LaunchedEffect(player, state.stream) {
        val stream = state.stream
        if (stream == null) player?.stop() else player?.open(stream.location, state.startAtMillis)
    }
    LaunchedEffect(state.finished) { if (state.finished) onExit() }
    LaunchedEffect(player, state.stream) {
        while (true) {
            delay(RECORD_MILLIS)
            if (player?.status?.value == PlaybackStatus.Playing) {
                onProgress(player.positionMillis, player.durationMillis)
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VideoSurface(player?.player)
        if (player != null) WatchOverlay(state, player, onNext, onExit)
    }
}

@Composable
private fun WatchOverlay(
    state: WatchUiState,
    player: OnDemandPlayer,
    onNext: () -> Unit,
    onExit: () -> Unit,
) {
    val status by player.status.collectAsStateWithLifecycle()
    val paused by player.paused.collectAsStateWithLifecycle()
    val tracks by player.tracks.collectAsStateWithLifecycle()
    var position by remember { mutableLongStateOf(0) }
    var seekTarget by remember { mutableStateOf<Long?>(null) }
    var visible by remember { mutableStateOf(true) }
    var choosingTracks by remember { mutableStateOf(false) }
    var landing by remember { mutableStateOf(WatchControl.Play) }
    var landings by remember { mutableIntStateOf(0) }
    var keyPresses by remember { mutableIntStateOf(0) }
    var onNextButton by remember { mutableStateOf(false) }
    val video = remember { FocusRequester() }
    val controls = remember { WatchControl.entries.associateWith { FocusRequester() } }

    val failed = state.error != null || status is PlaybackStatus.Failed
    val upNext = state.next != null && UpNext.isDue(position, player.durationMillis)
    val canHide = status == PlaybackStatus.Playing && !paused && !failed
    val show = { control: WatchControl ->
        landing = control
        landings++
        visible = true
    }
    val skip = { forward: Boolean, repeats: Int ->
        seekTarget = SeekSteps.next(seekTarget ?: position, repeats, forward, player.durationMillis)
    }
    val playPause = { if (failed) player.retry() else player.togglePause() }
    val actions =
        WatchActions(
            onRestart = { player.seekTo(0) },
            onSkip = skip,
            onPlayPause = playPause,
            onRetry = player::retry,
            onNext = onNext,
            onTracks = { choosingTracks = true },
            onHide = { visible = false },
            onNextFocused = { onNextButton = it },
        )

    LaunchedEffect(player) {
        while (true) {
            position = player.positionMillis
            delay(TICK_MILLIS)
        }
    }
    // Several presses become one jump.
    LaunchedEffect(seekTarget) {
        val target = seekTarget ?: return@LaunchedEffect
        delay(SEEK_SETTLE_MILLIS)
        player.seekTo(target)
        position = target
        seekTarget = null
    }
    LaunchedEffect(state.episode?.id) { show(WatchControl.Play) }
    // Once per episode, so dismissing the offer is final.
    LaunchedEffect(state.episode?.id, upNext) { if (upNext && !choosingTracks) show(WatchControl.Next) }
    LaunchedEffect(visible, landings, choosingTracks) {
        if (choosingTracks) return@LaunchedEffect
        // The controls are there from the next frame on.
        if (visible) withFrameNanos {}
        if (visible) controls.getValue(landing).requestFocus() else video.requestFocus()
    }
    val offering = upNext && onNextButton
    LaunchedEffect(visible, keyPresses, canHide, choosingTracks, offering, seekTarget == null) {
        if (!canHide || choosingTracks || offering || seekTarget != null) return@LaunchedEffect
        delay(CONTROLS_MILLIS)
        visible = false
    }
    BackHandler {
        when {
            choosingTracks -> {
                choosingTracks = false
                landing = WatchControl.Tracks
            }

            visible && canHide -> {
                visible = false
            }

            else -> {
                onExit()
            }
        }
    }

    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            val key = event.nativeKeyEvent
            if (key.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
            keyPresses++
            when (key.keyCode) {
                KeyEvent.KEYCODE_MEDIA_REWIND -> skip(false, key.repeatCount)
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> skip(true, key.repeatCount)
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> if (key.repeatCount == 0) playPause()
                KeyEvent.KEYCODE_MEDIA_NEXT -> if (key.repeatCount == 0 && state.next != null) onNext()
                else -> return@onPreviewKeyEvent false
            }
            visible = true
            true
        },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .focusRequester(video)
                .onOk {
                    playPause()
                    show(WatchControl.Play)
                }.onKeyEvent { event ->
                    val key = event.nativeKeyEvent
                    val press = key.action == KeyEvent.ACTION_DOWN
                    when (key.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (press) {
                                skip(key.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT, key.repeatCount)
                                show(WatchControl.Position)
                            }
                        }

                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (press) show(WatchControl.Play)
                        }

                        else -> {
                            return@onKeyEvent false
                        }
                    }
                    true
                }.focusable(),
        )
        PlaybackStatusMessage(status, state.error, Modifier.align(Alignment.Center))
        if (visible) {
            val progress = WatchProgress(seekTarget ?: position, player.durationMillis, paused, failed, tracks)
            WatchControls(state, progress, actions, controls, Modifier.align(Alignment.BottomStart))
        }
        if (choosingTracks) {
            TracksPanel(
                tracks = tracks,
                onAudio = player::select,
                onSubtitles = { it?.let(player::select) ?: player.disableSubtitles() },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/** The player exists only while the app is visible, which frees the provider connection on exit. */
@Composable
private fun rememberOnDemandPlayer(
    onReload: () -> Unit,
    onEnded: () -> Unit,
    onProgress: (Long, Long) -> Unit,
): OnDemandPlayer? {
    val context = LocalContext.current
    val reload by rememberUpdatedState(onReload)
    val ended by rememberUpdatedState(onEnded)
    val progress by rememberUpdatedState(onProgress)
    var player by remember { mutableStateOf<OnDemandPlayer?>(null) }
    LifecycleStartEffect(Unit) {
        val created = OnDemandPlayer(context, requestStream = { reload() }, onEnded = { ended() })
        player = created
        onStopOrDispose {
            if (created.status.value == PlaybackStatus.Playing) {
                progress(created.positionMillis, created.durationMillis)
            }
            player = null
            created.release()
        }
    }
    return player
}
