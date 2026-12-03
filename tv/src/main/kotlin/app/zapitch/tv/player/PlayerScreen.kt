package app.zapitch.tv.player

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import app.zapitch.domain.model.Buffering
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.PictureFit
import app.zapitch.domain.model.Station
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.presentation.catchup.recorded
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.player.PlayerUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

private const val INFO_MILLIS = 4_000L

/** Someone choosing a button needs longer than someone reading a name. */
private const val CHOOSING_MILLIS = 8_000L

/** Of the screen's width: names and what's on stay readable, and the picture stays in view beside it. */
private const val LIST_WIDTH = 0.45f

@Composable
fun PlayerScreen(
    state: PlayerUiState,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onLastChannel: () -> Unit,
    onQuality: (Channel) -> Unit,
    onToggleFavorite: () -> Unit,
    channels: Flow<List<StationItem>>,
    onChoose: (Station) -> Unit,
    onToggleFavoriteOf: (Station) -> Unit,
    onCatchUp: (Station, Channel) -> Unit,
    onReload: () -> Unit,
    onFailed: (PlaybackFailure) -> Unit,
    videoOptions: VideoOptions,
) {
    val player = rememberLivePlayer(state.buffering, onReload)
    var keyPresses by remember { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(true) }
    var inControls by remember { mutableStateOf(false) }
    var listOpen by remember { mutableStateOf(false) }

    // Leaving the list goes back to the button that opened it.
    var backFromList by remember { mutableStateOf(false) }
    val video = remember { FocusRequester() }
    val star = remember { FocusRequester() }
    val listButton = remember { FocusRequester() }
    val openControls = {
        visible = true
        inControls = true
    }

    LaunchedEffect(player, state.stream) {
        val stream = state.stream
        if (stream == null) player?.stop() else player?.open(stream.location)
    }
    LaunchedEffect(state.channel?.key) { visible = true }
    LaunchedEffect(state.channel?.key, keyPresses, visible, inControls) {
        delay(if (inControls) CHOOSING_MILLIS else INFO_MILLIS)
        visible = false
        inControls = false
    }
    LaunchedEffect(inControls, listOpen) {
        if (listOpen) return@LaunchedEffect
        // The controls are there from the next frame on.
        if (inControls) withFrameNanos {}
        when {
            !inControls -> video.requestFocus()
            backFromList -> listButton.requestFocus()
            else -> star.requestFocus()
        }
        backFromList = false
    }
    BackHandler(enabled = inControls) {
        visible = false
        inControls = false
    }
    BackHandler(enabled = listOpen) {
        listOpen = false
        backFromList = true
        openControls()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Before the controls, so changing channel works from them too.
            .onPreviewKeyEvent { event ->
                // Up and down move through the list instead.
                if (listOpen) return@onPreviewKeyEvent false
                val key = event.nativeKeyEvent
                val step =
                    when (key.keyCode) {
                        KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_DPAD_UP -> onNext

                        KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_DPAD_DOWN -> onPrevious

                        // Remotes with number keys often have one for this.
                        KeyEvent.KEYCODE_LAST_CHANNEL -> onLastChannel

                        else -> null
                    }
                if (key.action == KeyEvent.ACTION_DOWN) {
                    keyPresses++
                    if (step != null && key.repeatCount == 0) {
                        inControls = false
                        step()
                    }
                }
                step != null
            },
    ) {
        VideoSurface(player?.player, videoOptions)
        Box(
            Modifier
                .fillMaxSize()
                .focusRequester(video)
                .onOk {
                    val failed = state.error != null || player?.status?.value is PlaybackStatus.Failed
                    if (failed) player?.retry() else openControls()
                }.onKeyEvent { event ->
                    val key = event.nativeKeyEvent
                    val sideways =
                        key.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || key.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    if (sideways && key.action == KeyEvent.ACTION_DOWN) openControls()
                    sideways
                }.focusable(),
        )
        player?.let {
            val status by it.status.collectAsStateWithLifecycle()
            LaunchedEffect(status) { (status as? PlaybackStatus.Failed)?.let { failed -> onFailed(failed.failure) } }
            PlaybackStatusMessage(status, state.error, Modifier.align(Alignment.Center))
        }
        val station = state.station
        val channel = state.channel
        if (listOpen && station != null) {
            ChannelList(
                channels = channels,
                playing = station,
                onChoose = {
                    listOpen = false
                    onChoose(it)
                },
                onToggleFavorite = onToggleFavoriteOf,
                modifier = Modifier.align(Alignment.CenterStart).fillMaxWidth(LIST_WIDTH),
            )
        } else if (visible && station != null && channel != null) {
            LiveControls(
                station = station,
                playing = channel,
                favorite = state.favorite,
                guide = state.guide,
                starFocus = star,
                listFocus = listButton,
                onChannels = {
                    visible = false
                    inControls = false
                    listOpen = true
                },
                onToggleFavorite = onToggleFavorite,
                last = state.last,
                onLastChannel = onLastChannel,
                onCatchUp = station.recorded(channel)?.let { recorded -> { onCatchUp(station, recorded) } },
                onQuality = onQuality,
            )
        }
    }
}

/** The player exists only while the app is visible, which frees the provider connection on exit. */
@Composable
private fun rememberLivePlayer(
    buffering: Buffering,
    onReload: () -> Unit,
): LivePlayer? {
    val reload by rememberUpdatedState(onReload)
    val context = LocalContext.current
    var player by remember { mutableStateOf<LivePlayer?>(null) }
    LifecycleStartEffect(buffering) {
        val created = LivePlayer(context, buffering, requestStream = { reload() })
        player = created
        onStopOrDispose {
            player = null
            created.release()
        }
    }
    return player
}
