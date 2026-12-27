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
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zapitch.domain.model.Buffering
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.PictureFit
import app.zapitch.domain.model.Station
import app.zapitch.domain.playback.LivePauseState
import app.zapitch.domain.playback.MediaTrack
import app.zapitch.domain.playback.MediaTracks
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.presentation.catchup.recorded
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.player.ChannelNumber
import app.zapitch.presentation.player.ChannelStrip
import app.zapitch.presentation.player.PlayerUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.digitKeys
import app.zapitch.tv.ui.theme.screenMargin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.time.Duration.Companion.seconds

private val INFO = 4.seconds

/** Someone choosing a button needs longer than someone reading a name. */
private val CHOOSING = 8.seconds

/** Of the screen's width: names and what's on stay readable, and the picture stays in view beside it. */
private const val LIST_WIDTH = 0.45f

/** How long a number waits for another digit, as on a TV. */
private val TYPING = 2.seconds

private val pauseKeys =
    setOf(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE)

private val zapKeys = setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)
private val skipKeys = setOf(KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)

/** What can open beside the picture. Up and down move in it rather than change channel. */
private enum class Aside {
    Channels,
    More,
    Tracks,
    Numbers,
}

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
    sleep: Sleep,
    /** Goes to the favorite with this number. False when there's none. */
    onTune: (Int) -> Boolean = { false },
    /** Channels to switch to, which the controls show below their buttons. */
    strip: Flow<ChannelStrip> = emptyFlow(),
    onChooseAmong: (Station, List<Station>) -> Unit = { _, _ -> },
) {
    val player = rememberLivePlayer(state.buffering, state.livePause, onReload)
    val pause = player?.pause?.collectAsStateWithLifecycle()?.value ?: LivePauseState()
    var keyPresses by remember { mutableIntStateOf(0) }
    var visible by remember { mutableStateOf(true) }
    var inControls by remember { mutableStateOf(false) }
    var aside by remember { mutableStateOf<Aside?>(null) }
    var typed by remember { mutableStateOf("") }
    var missing by remember { mutableStateOf<Int?>(null) }

    val video = remember { FocusRequester() }
    val focus = remember { LiveFocus() }
    val rewind = rememberLiveRewind(player, state.channel?.key, shown = visible)
    val openControls = { on: FocusRequester ->
        focus.landing = on
        visible = true
        inControls = true
    }
    val firstButton = if (pause.available) focus.play else focus.star
    val closeControls = {
        visible = false
        inControls = false
    }
    val open = { panel: Aside ->
        visible = false
        inControls = false
        aside = panel
    }

    PlayStream(
        player,
        state.stream,
        onReload,
        stop = { stop() },
        open = { open(it.location, state.station?.name.orEmpty()) },
    )
    LaunchedEffect(state.channel?.key) { visible = true }
    LaunchedEffect(pause.paused) {
        // Paused, the controls stay, as they say how to carry on.
        if (pause.paused) visible = true
    }
    LaunchedEffect(state.channel?.key, keyPresses, visible, inControls, pause.paused) {
        if (pause.paused) return@LaunchedEffect
        delay(if (inControls) CHOOSING else INFO)
        closeControls()
    }
    LaunchedEffect(inControls, aside) {
        if (aside != null) return@LaunchedEffect
        // The controls are there from the next frame on.
        if (inControls) withFrameNanos {}
        (if (inControls) focus.landing else video).requestFocus()
    }
    val tune = {
        val number = typed.toIntOrNull()
        typed = ""
        if (number != null && !onTune(number)) missing = number
    }
    val type = { digit: Int ->
        typed = ChannelNumber.type(typed, digit)
        missing = null
    }
    // The pad waits for Go, since moving to each digit takes longer than pressing it.
    LaunchedEffect(typed, aside == Aside.Numbers) {
        if (typed.isEmpty() || aside == Aside.Numbers) return@LaunchedEffect
        if (!ChannelNumber.complete(typed, state.favoriteCount)) delay(TYPING)
        tune()
    }
    LaunchedEffect(missing) {
        if (missing == null) return@LaunchedEffect
        delay(TYPING)
        missing = null
    }
    BackHandler(enabled = inControls) { closeControls() }
    BackHandler(enabled = aside != null) {
        // Leaving the pad is changing one's mind.
        if (aside == Aside.Numbers) typed = ""
        // Back to the button that opened it.
        val opener = if (aside == Aside.Channels) focus.list else focus.more
        aside = null
        openControls(opener)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Before the controls, so the channel keys work from them too.
            .onPreviewKeyEvent { event ->
                val key = event.nativeKeyEvent
                val digit = digitKeys[key.keyCode]
                if (digit != null) {
                    if (key.action == KeyEvent.ACTION_DOWN && key.repeatCount == 0) type(digit)
                    return@onPreviewKeyEvent true
                }
                // Paused by another app, a channel without live pause still plays again on these keys.
                if (key.keyCode in pauseKeys && (pause.available || pause.paused)) {
                    if (key.action == KeyEvent.ACTION_DOWN && key.repeatCount == 0) {
                        when (key.keyCode) {
                            KeyEvent.KEYCODE_MEDIA_PAUSE -> player?.pause()
                            KeyEvent.KEYCODE_MEDIA_PLAY -> player?.resume()
                            else -> player?.togglePause()
                        }
                        visible = true
                    }
                    return@onPreviewKeyEvent true
                }
                if (key.keyCode in skipKeys && pause.rewindable) {
                    if (key.action == KeyEvent.ACTION_DOWN) {
                        visible = true
                        rewind.skip(key.keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, key.repeatCount)
                    }
                    return@onPreviewKeyEvent true
                }
                if (aside != null) return@onPreviewKeyEvent false
                if (inControls && key.keyCode in zapKeys) {
                    // They move between the line, the buttons and the strip.
                    if (key.action == KeyEvent.ACTION_DOWN) keyPresses++
                    return@onPreviewKeyEvent false
                }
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
                    if (failed) player?.retry() else openControls(firstButton)
                }.onKeyEvent { event ->
                    val key = event.nativeKeyEvent
                    val sideways =
                        key.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || key.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    if (sideways && key.action == KeyEvent.ACTION_DOWN) {
                        // Where they can move through what's kept, without having moved yet: a stray press shouldn't.
                        openControls(if (pause.rewindable) focus.line else firstButton)
                    }
                    sideways
                }.focusable(),
        )
        val tracks =
            player
                ?.tracks
                ?.tracks
                ?.collectAsStateWithLifecycle()
                ?.value ?: MediaTracks()
        player?.let {
            val status by it.status.collectAsStateWithLifecycle()
            LaunchedEffect(status) { (status as? PlaybackStatus.Failed)?.let { failed -> onFailed(failed.failure) } }
            PlaybackStatusMessage(status, state.error, Modifier.align(Alignment.Center))
        }
        val station = state.station
        val channel = state.channel
        if (aside == Aside.Channels && station != null) {
            ChannelList(
                channels = channels,
                playing = station,
                onChoose = {
                    aside = null
                    onChoose(it)
                },
                onToggleFavorite = onToggleFavoriteOf,
                modifier = Modifier.align(Alignment.CenterStart).fillMaxWidth(LIST_WIDTH),
            )
        } else if (aside == Aside.More && station != null && channel != null) {
            val close = { action: () -> Unit ->
                {
                    aside = null
                    action()
                }
            }
            MorePanel(
                liveMore(
                    station = station,
                    playing = channel,
                    guide = state.guide,
                    last = state.last,
                    onLastChannel = close(onLastChannel),
                    onCatchUp = station.recorded(channel)?.let { recorded -> close { onCatchUp(station, recorded) } },
                    onNumbers = if (state.favoriteCount > 0) ({ open(Aside.Numbers) }) else null,
                    onTracks = if (tracks.offersChoice) ({ open(Aside.Tracks) }) else null,
                    onQuality = { variant -> close { onQuality(variant) }() },
                    // It stays open for these, since each press moves to the next choice.
                    video = videoOptions,
                    sleep = sleep,
                ),
                Modifier.align(Alignment.CenterEnd),
            )
        } else if (aside == Aside.Tracks && player != null) {
            TracksPanel(
                tracks = tracks,
                onAudio = player.tracks::select,
                onSubtitles = { it?.let(player.tracks::select) ?: player.tracks.disableSubtitles() },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        } else if (aside == Aside.Numbers) {
            NumberPad(
                onDigit = type,
                onDelete = { typed = typed.dropLast(1) },
                onGo = {
                    aside = null
                    tune()
                },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        } else if (visible && station != null && channel != null) {
            LiveControls(
                station = station,
                playing = channel,
                favorite = state.favorite,
                guide = state.guide,
                focus = focus,
                actions =
                    LiveActions(
                        onChannels = { open(Aside.Channels) },
                        onToggleFavorite = onToggleFavorite,
                        onMore = { open(Aside.More) },
                        onHide = closeControls,
                    ),
                number = state.number,
                pause =
                    LivePauseControls(
                        pause,
                        kept = { rewind.kept },
                        onPlayPause = { player?.togglePause() },
                        onSkip = rewind::skip,
                        onLive = {
                            rewind.forget()
                            player?.goLive()
                        },
                    ),
                strip = {
                    // Only once someone is choosing: zapping, the picture is the point.
                    if (inControls) {
                        LiveStrip(strip, station) { chosen, among ->
                            inControls = false
                            onChooseAmong(chosen, among)
                        }
                    }
                },
            )
        }
        val shown = missing?.let { stringResource(R.string.no_favorite_number, it) } ?: typed.ifEmpty { null }
        // Beside the pad when it's open, so both are in view.
        val corner = if (aside == Aside.Numbers) Alignment.CenterStart else Alignment.TopEnd
        shown?.let { TypedNumber(it, Modifier.align(corner).screenMargin()) }
    }
}

/** The player exists only while the app is visible, which frees the provider connection on exit. */
@Composable
private fun rememberLivePlayer(
    buffering: Buffering,
    livePause: LivePause,
    onReload: () -> Unit,
): LivePlayer? {
    val reload by rememberUpdatedState(onReload)
    val context = LocalContext.current
    var player by remember { mutableStateOf<LivePlayer?>(null) }
    LifecycleStartEffect(buffering, livePause) {
        val created = LivePlayer(context, buffering, livePause, requestStream = { reload() })
        player = created
        onStopOrDispose {
            player = null
            created.release()
        }
    }
    return player
}
