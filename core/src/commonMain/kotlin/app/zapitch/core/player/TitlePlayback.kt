package app.zapitch.core.player

import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Progress
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.PlaybackRecovery
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.domain.playback.SeekSteps
import app.zapitch.presentation.ondemand.UpNext
import app.zapitch.presentation.ondemand.WatchUiState
import app.zapitch.presentation.player.StreamRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** The next episode, offered as the credits run. */
public data class UpNextOffer(
    val episode: Episode,
    /** Until it starts on its own, or null when it won't. */
    val countdownMillis: Long?,
)

/** What a title's playback asks for and reports, as `WatchViewModel` takes it. */
public interface TitleWatch {
    /** A new link to the same title, to go on where it was. */
    public fun reload()

    public fun onProgress(
        positionMillis: Long,
        durationMillis: Long,
    )

    public fun onEnded()

    public fun next()

    public fun play(episode: Episode)
}

/**
 * A film or an episode in a [TitlePlayer]: plays what [states] asks for, keeps its place, recovers from failures and
 * offers the next episode. As [LivePlayback] is for live TV, and like it lives on [scope]'s thread.
 */
public class TitlePlayback(
    private val player: TitlePlayer,
    states: Flow<WatchUiState>,
    private val watch: TitleWatch,
    private val scope: CoroutineScope,
    time: TimeSource = TimeSource.Monotonic,
    private val recovery: PlaybackRecovery = PlaybackRecovery(),
) : StreamEvents {
    private val lag = LagRetries(scope, time)
    private var shown = WatchUiState()
    private var reconnect: Job? = null
    private var seeking: Job? = null

    /** How far this stream got, or null until it plays: where it starts isn't yet a place to keep. */
    private var reached: Progress? = null
    private var ticks = 0

    /** Whether the stream failed and the next one isn't open yet, so the player has nothing to move through. */
    private var dropped = false

    /** Where it was moved to while [dropped], for the next stream to start at: its link may already be on its way. */
    private var movedTo: Long? = null

    /** Where the stream last stopped too early, until playback gets past it. */
    private var cutShortAt: Long? = null
    private var dismissed = false
    private var offeredAt: Long? = null

    private val _progress = MutableStateFlow(Progress(0, 0))
    private val _paused = MutableStateFlow(false)
    private val _upNext = MutableStateFlow<UpNextOffer?>(null)

    public val status: StateFlow<PlaybackStatus> = recovery.status

    /** Where it is, or where it's being moved to. */
    public val progress: StateFlow<Progress> = _progress.asStateFlow()
    public val paused: StateFlow<Boolean> = _paused.asStateFlow()
    public val upNext: StateFlow<UpNextOffer?> = _upNext.asStateFlow()

    private val following = scope.launch { states.collect(::follow) }
    private val ticking =
        scope.launch {
            while (true) {
                delay(TICK)
                tick()
            }
        }

    /** Keeps the place too: a paused film is often left by quitting the app. */
    public fun pause() {
        _paused.value = true
        player.pause()
        keepPlace()
    }

    public fun resume() {
        _paused.value = false
        player.resume()
    }

    /** Several presses become one jump. */
    public fun skip(forward: Boolean) {
        val now = _progress.value
        seekTo(SeekSteps.next(now.positionMillis, repeats = 0, forward, now.durationMillis))
    }

    public fun seekTo(positionMillis: Long) {
        val end = _progress.value.durationMillis
        if (reached == null || end <= 0) return
        val target = positionMillis.coerceIn(0, end)
        _progress.value = Progress(target, end)
        cutShortAt = null
        if (dropped) {
            movedTo = target
            reached = _progress.value
            keepPlace()
            return
        }
        seeking?.cancel()
        seeking =
            scope.launch {
                delay(SEEK_SETTLE)
                seeking = null
                reached = Progress(target, end)
                player.seekTo(target)
            }
    }

    public fun playNext() {
        keepPlace()
        watch.next()
    }

    public fun play(episode: Episode) {
        keepPlace()
        _paused.value = false
        watch.play(episode)
    }

    /** Watches the credits. The offer doesn't come back for this episode. */
    public fun dismissUpNext() {
        dismissed = true
        _upNext.value = null
    }

    /** Frees the provider connection for good, and keeps the place. */
    public fun close() {
        keepPlace()
        following.cancel()
        ticking.cancel()
        stop()
    }

    override fun opening(): Unit = lag.opening()

    override fun ready(): Unit = recovery.ready()

    override fun buffering(): Unit = recovery.buffering()

    override fun letGo(): Unit = lag.letGo()

    /**
     * A dropped connection also looks like the end. Unless it ends at the same place again, when the file is shorter
     * than it says or doesn't say, it isn't taken for having been watched.
     */
    override fun ended() {
        val last = reached
        val cut = cutShortAt
        val over =
            if (last == null) {
                // Opened again where it stopped, and there was nothing more.
                cut != null
            } else {
                val nearEnd = last.durationMillis > 0 && last.durationMillis - last.positionMillis <= END_MILLIS
                nearEnd || (cut != null && abs(last.positionMillis - cut) <= SAME_PLACE_MILLIS)
            }
        if (over) {
            // It was watched to the end, so closing has no place to keep.
            forgetPlace()
            watch.onEnded()
        } else {
            cutShortAt = last?.positionMillis
            fail(PlaybackFailure.Interrupted)
        }
    }

    override fun failed(
        httpStatus: Int?,
        notVideo: Boolean,
    ) {
        val failure = if (notVideo) PlaybackFailure.NotVideo else PlaybackFailure.of(httpStatus)
        if (!lag.takes(failure)) fail(failure)
    }

    private fun fail(failure: PlaybackFailure) {
        if (reconnect?.isActive == true) return
        keepPlace()
        lag.forget()
        if (seeking != null) reached = _progress.value
        cancelSeek()
        dropped = true
        player.stop()
        val wait = recovery.failed(failure) ?: return
        reconnect =
            scope.launch {
                delay(wait)
                reconnect = null
                watch.reload()
            }
    }

    private fun follow(state: WatchUiState) {
        if (state.episode?.id != shown.episode?.id) {
            dismissed = false
            cutShortAt = null
            _upNext.value = null
            offeredAt = null
            // Not for the first one, which can be paused before it's known.
            if (shown.episode != null) _paused.value = false
        }
        // The state also changes as progress is kept, which is nothing to the player.
        val changed = state.stream != shown.stream
        shown = state
        if (!changed) return
        val stream = state.stream
        if (stream == null) stop() else open(stream, state.startAtMillis)
    }

    private fun open(
        stream: StreamRequest,
        startAtMillis: Long,
    ) {
        reconnect?.cancel()
        reconnect = null
        val from = movedTo ?: startAtMillis
        forgetPlace()
        _progress.value = Progress(from, 0)
        recovery.opening()
        lag.open {
            player.open(stream.location, from)
            if (_paused.value) player.pause()
        }
    }

    private fun stop() {
        reconnect?.cancel()
        reconnect = null
        forgetPlace()
        lag.forget()
        recovery.stopped()
        player.stop()
    }

    private fun forgetPlace() {
        cancelSeek()
        reached = null
        dropped = false
        movedTo = null
        ticks = 0
    }

    private fun cancelSeek() {
        seeking?.cancel()
        seeking = null
    }

    private fun tick() {
        if (status.value != PlaybackStatus.Playing || seeking != null) return
        val position = player.positionMillis
        if (position < 0) return
        val now = Progress(position, player.durationMillis)
        reached = now
        _progress.value = now
        cutShortAt?.let { if (position > it + SAME_PLACE_MILLIS) cutShortAt = null }
        if (++ticks % TICKS_PER_RECORD == 0) keepPlace()
        offerNext(now)
    }

    private fun offerNext(now: Progress) {
        val next = shown.next
        if (next == null || dismissed || !UpNext.isDue(now.positionMillis, now.durationMillis)) {
            offeredAt = null
            _upNext.value = null
            return
        }
        val since = offeredAt ?: now.positionMillis.also { offeredAt = it }
        val countdown = if (shown.autoplay) UpNext.countdownLeft(since, now.positionMillis) else null
        if (countdown == 0L) {
            // Finding the next one takes a moment, and it's asked for once.
            dismissUpNext()
            playNext()
        } else {
            _upNext.value = UpNextOffer(next, countdown)
        }
    }

    private fun keepPlace() {
        // Where it's being moved to, if it's left before it gets there.
        val place = if (seeking != null) _progress.value else reached
        place?.let { watch.onProgress(it.positionMillis, it.durationMillis) }
    }

    private companion object {
        val TICK = 500.milliseconds
        val SEEK_SETTLE = 400.milliseconds

        /** Every ten seconds. */
        const val TICKS_PER_RECORD = 20
        const val END_MILLIS = 15_000L

        /** The place is read twice a second, and a stream may open again a little before it. */
        const val SAME_PLACE_MILLIS = 2_000L
    }
}
