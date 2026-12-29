package app.zapitch.tv.player.ondemand

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.PictureFit
import app.zapitch.domain.playback.PlaybackSpeed
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.presentation.ondemand.UpNext
import app.zapitch.presentation.ondemand.WatchUiState
import app.zapitch.tv.player.MorePanel
import app.zapitch.tv.player.PlayStream
import app.zapitch.tv.player.PlaybackStatusMessage
import app.zapitch.tv.player.Sleep
import app.zapitch.tv.player.TracksPanel
import app.zapitch.tv.player.VideoOptions
import app.zapitch.tv.player.VideoSurface
import app.zapitch.tv.player.onOk
import app.zapitch.tv.ui.ondemand.TitleBackdrop
import app.zapitch.tv.ui.ondemand.rememberBackdrop
import app.zapitch.tv.ui.theme.screenMargin
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val CONTROLS = 8.seconds
private val RECORD = 10.seconds
private val TICK = 500.milliseconds
private val SEEK_SETTLE = 400.milliseconds

@Composable
fun WatchScreen(
    state: WatchUiState,
    onProgress: (positionMillis: Long, durationMillis: Long) -> Unit,
    onEnded: () -> Unit,
    onNext: () -> Unit,
    onReload: () -> Unit,
    onExit: () -> Unit,
    videoOptions: VideoOptions,
    sleep: Sleep,
    onEpisode: (Episode) -> Unit = {},
) {
    val player = rememberOnDemandPlayer(onReload, onEnded, onProgress)
    PlayStream(
        player,
        state.stream,
        onReload,
        stop = { stop() },
        open = { open(it.location, state.startAtMillis, state.name) },
    )
    LaunchedEffect(state.finished) { if (state.finished) onExit() }
    LaunchedEffect(player, state.stream) {
        while (true) {
            delay(RECORD)
            if (player?.status?.value == PlaybackStatus.Playing) {
                onProgress(player.positionMillis, player.durationMillis)
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val status = player?.status?.collectAsStateWithLifecycle()?.value
        val paused = player?.paused?.collectAsStateWithLifecycle()?.value == true
        // Left paused, the same picture would stay on for hours, which some screens keep a trace of.
        VideoSurface(player?.player, videoOptions, awake = !paused)
        var started by remember(state.episode?.id) { mutableStateOf(false) }
        if (status == PlaybackStatus.Playing) LaunchedEffect(state.episode?.id) { started = true }
        StartingPicture(state.pictureUrl, visible = !started)
        if (player != null) WatchOverlay(state, player, onNext, onEpisode, onExit, videoOptions, sleep)
    }
}

/** The title's picture while its video starts, which can take seconds, rather than a black screen. */
@Composable
internal fun StartingPicture(
    url: String?,
    visible: Boolean,
) {
    if (url == null) return
    AnimatedVisibility(visible, enter = EnterTransition.None, exit = fadeOut()) {
        Box(
            Modifier.fillMaxSize().testTag(STARTING_PICTURE),
        ) { TitleBackdrop(rememberBackdrop(url, detailsKnown = true)) }
    }
}

internal const val STARTING_PICTURE = "starting picture"

@Composable
private fun WatchOverlay(
    state: WatchUiState,
    player: OnDemandPlayer,
    onNext: () -> Unit,
    onEpisode: (Episode) -> Unit,
    onExit: () -> Unit,
    videoOptions: VideoOptions,
    sleep: Sleep,
) {
    val status by player.status.collectAsStateWithLifecycle()
    val paused by player.paused.collectAsStateWithLifecycle()
    val tracks by player.tracks.tracks.collectAsStateWithLifecycle()
    val speed by player.speed.collectAsStateWithLifecycle()
    // The player goes when the app does, and its speed with it.
    var chosenSpeed by rememberSaveable { mutableFloatStateOf(PlaybackSpeed.NORMAL) }
    LaunchedEffect(player, chosenSpeed) { player.setSpeed(chosenSpeed) }
    var position by remember { mutableLongStateOf(0) }
    val seek = remember(player) { WatchSeek({ player.positionMillis }, { player.durationMillis }) }
    var visible by remember { mutableStateOf(true) }
    var choosingTracks by remember { mutableStateOf(false) }
    var choosingEpisodes by remember { mutableStateOf(false) }
    var choosingMore by remember { mutableStateOf(false) }
    // A panel takes over the remote, so the controls wait and Up next stays away.
    val choosing = choosingTracks || choosingEpisodes || choosingMore
    var landing by remember { mutableStateOf(WatchControl.Play) }
    var landings by remember { mutableIntStateOf(0) }
    var keyPresses by remember { mutableIntStateOf(0) }
    val video = remember { FocusRequester() }
    val controls = remember { WatchControl.entries.associateWith { FocusRequester() } }
    val playNow = remember { FocusRequester() }
    // Per episode, so dismissing the offer is final for that episode.
    var dismissed by remember(state.episode?.id) { mutableStateOf(false) }
    var offeredAt by remember(state.episode?.id) { mutableStateOf<Long?>(null) }

    val failed = state.error != null || status is PlaybackStatus.Failed
    val next = state.next
    val offering =
        next != null && !dismissed && !choosing && !failed &&
            UpNext.isDue(position, player.durationMillis)
    val countdown = offeredAt.takeIf { offering && state.autoplay }?.let { UpNext.countdownLeft(it, position) }
    val canHide = status == PlaybackStatus.Playing && !paused && !failed
    // Paused, the buttons give way too, to what's being watched.
    val canRest = canHide || (paused && !failed)
    val show = { control: WatchControl ->
        landing = control
        landings++
        visible = true
    }
    val playPause = { if (failed) player.retry() else player.togglePause() }
    val actions =
        WatchActions(
            onSkip = seek::skip,
            onPlayPause = playPause,
            onRetry = player::retry,
            onNext = onNext,
            onMore = { choosingMore = true },
            onHide = { visible = false },
        )

    LaunchedEffect(player, visible || offering) {
        while (true) {
            val now = player.positionMillis
            val end = player.durationMillis
            // Hidden, the screen needs only the moment Up next is due: anything else would rebuild it twice a second
            // through the whole film, to show nothing new.
            if (visible || offering || UpNext.isDue(now, end) != UpNext.isDue(position, end)) position = now
            delay(TICK)
        }
    }
    // Several presses become one jump.
    LaunchedEffect(seek.target) {
        val target = seek.target ?: return@LaunchedEffect
        delay(SEEK_SETTLE)
        player.seekTo(target)
        position = target
        seek.forget()
    }
    LaunchedEffect(state.episode?.id) { show(WatchControl.Play) }
    LaunchedEffect(offering) {
        // Counted from when it's offered, and again if it's offered again after seeking back.
        offeredAt = if (offering) offeredAt ?: position else null
        if (offering) visible = false
    }
    LaunchedEffect(countdown == 0L) { if (countdown == 0L) onNext() }
    LaunchedEffect(visible, landings, choosing, offering) {
        if (choosing) return@LaunchedEffect
        // The controls are there from the next frame on.
        if (visible || offering) withFrameNanos {}
        when {
            offering -> playNow.requestFocus()
            visible -> controls.getValue(landing).requestFocus()
            else -> video.requestFocus()
        }
    }
    LaunchedEffect(visible, keyPresses, canRest, choosing, seek.target == null) {
        if (!canRest || choosing || seek.target != null) return@LaunchedEffect
        delay(CONTROLS)
        visible = false
    }
    BackHandler {
        when {
            // What More opens returns to More.
            choosingEpisodes || choosingTracks || choosingMore -> {
                choosingEpisodes = false
                choosingTracks = false
                choosingMore = false
                landing = WatchControl.More
            }

            offering -> {
                dismissed = true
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
                KeyEvent.KEYCODE_MEDIA_REWIND -> seek.skip(false, key.repeatCount)
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> seek.skip(true, key.repeatCount)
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
                                seek.skip(key.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT, key.repeatCount)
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
        if (paused && !failed && !visible && !choosing && !offering) {
            PauseScreen(state, position, player.durationMillis, speed)
        }
        val progress = WatchProgress(seek.target ?: position, player.durationMillis, paused, failed, tracks, speed)
        // More opens over the picture alone, as on the live player.
        if (visible && !offering && !choosingEpisodes && !choosingMore) {
            WatchControls(state, progress, actions, controls, landing)
        }
        if (choosingMore) {
            MorePanel(
                watchMore(
                    state,
                    progress,
                    onRestart = {
                        choosingMore = false
                        player.seekTo(0)
                        show(WatchControl.Play)
                    },
                    onEpisodes = {
                        choosingMore = false
                        choosingEpisodes = true
                    },
                    onTracks = {
                        choosingMore = false
                        choosingTracks = true
                    },
                    // It stays open for these, since each press moves to the next choice.
                    onSpeed = { chosenSpeed = PlaybackSpeed.after(speed) },
                    video = videoOptions,
                    sleep = sleep,
                ),
                Modifier.align(Alignment.CenterEnd),
            )
        }
        if (offering) {
            UpNextCard(
                next = next,
                countdownMillis = countdown,
                playFocus = playNow,
                onPlay = onNext,
                onDismiss = { dismissed = true },
                modifier = Modifier.align(Alignment.BottomEnd).screenMargin(),
            )
        }
        val playing = state.episode
        if (choosingEpisodes && playing != null) {
            EpisodesRow(
                seasons = state.seasons,
                playing = playing,
                progress = state.progress,
                onChoose = { episode ->
                    choosingEpisodes = false
                    if (episode.id != playing.id) onEpisode(episode)
                    show(WatchControl.Play)
                },
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
        if (choosingTracks) {
            TracksPanel(
                tracks = tracks,
                onAudio = player.tracks::select,
                onSubtitles = { it?.let(player.tracks::select) ?: player.tracks.disableSubtitles() },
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
