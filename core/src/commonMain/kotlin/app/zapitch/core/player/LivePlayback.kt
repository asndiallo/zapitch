package app.zapitch.core.player

import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.KeptLive
import app.zapitch.domain.playback.LivePauseState
import app.zapitch.domain.playback.LiveSession
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.PlaybackRecovery
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.domain.port.LiveEngine
import app.zapitch.presentation.player.StreamRequest
import app.zapitch.presentation.player.StreamStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * Live TV in a [LiveStreamPlayer]: plays each stream [streams] asks for, asks for it again with [requestStream] when
 * [recovery] says a failure is worth it, and tells [onFailed] of one that isn't, so another quality can be tried.
 * What to do with a stream, and whether to keep it so it can be paused, is [LiveSession]'s to say. A refusal that may
 * be the provider still counting our last stream is left to [LagRetries].
 *
 * Lives on [scope]'s thread, which is the one [player] reports on.
 */
public class LivePlayback(
    private val player: LiveStreamPlayer,
    streams: Flow<StreamRequest?>,
    livePause: Flow<LivePause>,
    private val requestStream: () -> Unit,
    private val onFailed: (PlaybackFailure) -> Unit,
    private val scope: CoroutineScope,
    time: TimeSource = TimeSource.Monotonic,
    private val recovery: PlaybackRecovery = PlaybackRecovery(),
) : StreamEvents,
    RecorderEvents {
    private val session = LiveSession(LivePause.Off, Engine())
    private var lastOpened: Int? = null
    private var reconnect: Job? = null

    private val lag = LagRetries(scope, time)
    private val _kept = MutableStateFlow<KeptLive?>(null)
    private var moving: Job? = null

    private val following =
        scope.launch {
            // A stream seen again, as when only the setting changed, is asked for again, so the change counts at once.
            combine(streams, livePause, ::Pair).collect { (stream, pause) ->
                session.livePause = pause
                follow(stream)
            }
        }
    private val ticking =
        scope.launch {
            session.pause
                .map { it.rewindable }
                .distinctUntilChanged()
                .collectLatest(::keepPlace)
        }

    public val status: StateFlow<PlaybackStatus> = recovery.status

    /** Whether it can be paused now, whether it is, and whether it can be gone back in. */
    public val pauseState: StateFlow<LivePauseState> = session.pause

    /** Where it is in what's kept, or where it's being moved to. Null when nothing is kept. */
    public val kept: StateFlow<KeptLive?> = _kept.asStateFlow()

    /** Does nothing while it can't be paused. */
    public fun pause(): Unit = session.pause()

    public fun resume() {
        // Paused for longer than is kept, it carries on from the oldest there is.
        player.kept?.let { if (moving == null && it.positionMillis < it.oldestMillis) session.seekTo(it.oldestMillis) }
        session.resume()
    }

    /** Several presses become one jump. */
    public fun skip(forward: Boolean) {
        val now = _kept.value ?: return
        seekTo(now.skip(now.positionMillis, repeats = 0, forward))
    }

    public fun seekTo(positionMillis: Long) {
        val now = _kept.value ?: return
        val target = positionMillis.coerceIn(now.oldestMillis, maxOf(now.oldestMillis, now.newestMillis))
        _kept.value = now.copy(positionMillis = target)
        moving?.cancel()
        moving =
            scope.launch {
                delay(SETTLE)
                moving = null
                session.seekTo(target)
            }
    }

    /** Back to what's on now. */
    public fun goLive() {
        cancelMove()
        session.goLive()
    }

    override fun ready(): Unit = recovery.ready()

    override fun buffering(): Unit = recovery.buffering()

    /** A live stream that ends has been dropped by the server. */
    override fun ended(): Unit = session.ended()

    override fun letGo(): Unit = lag.letGo()

    override fun opening(): Unit = lag.opening()

    override fun failed(
        httpStatus: Int?,
        notVideo: Boolean,
    ) {
        val failure = if (notVideo) PlaybackFailure.NotVideo else PlaybackFailure.of(httpStatus)
        if (!lag.takes(failure)) session.failed(failure, unknownContainer = false)
    }

    override fun keptReady(recording: Long): Unit = session.keptReady(recording)

    override fun notRecordable(recording: Long): Unit = session.notRecordable(recording)

    override fun recordingFailed(
        recording: Long,
        httpStatus: Int?,
    ) {
        val failure = PlaybackFailure.of(httpStatus)
        if (!lag.takes(failure)) session.recordingFailed(recording, failure)
    }

    /** Frees the provider connection for good. */
    public fun close() {
        following.cancel()
        ticking.cancel()
        cancelMove()
        session.stop()
    }

    private fun follow(stream: StreamRequest?) {
        when (StreamStep.of(stream, lastOpened)) {
            StreamStep.Stop -> {
                session.stop()
            }

            StreamStep.AskAgain -> {
                requestStream()
            }

            StreamStep.Open -> {
                if (stream != null) {
                    lastOpened = stream.number
                    cancelReconnect()
                    recovery.opening()
                    session.open(stream.location)
                }
            }
        }
    }

    /** Reads where it is while it's kept, for a line that moves. */
    private suspend fun keepPlace(rewindable: Boolean) {
        cancelMove()
        _kept.value = null
        while (rewindable) {
            if (moving == null) {
                _kept.value = player.kept?.let { it.copy(positionMillis = maxOf(it.positionMillis, it.oldestMillis)) }
            }
            delay(TICK)
        }
    }

    private fun cancelMove() {
        moving?.cancel()
        moving = null
    }

    private fun cancelReconnect() {
        reconnect?.cancel()
        reconnect = null
    }

    /** What [session] asks of the player. */
    private inner class Engine : LiveEngine {
        override fun playDirectly(
            location: StreamLocation,
            asHls: Boolean,
        ) {
            // The player finds out on its own what a stream holds.
            lag.open { player.open(location, startAtMillis = 0) }
        }

        override fun record(
            location: StreamLocation,
            recording: Long,
        ) {
            // It has no place yet in the channel it now keeps.
            cancelMove()
            lag.open { player.record(location, recording) }
        }

        override fun playKept(
            recording: Long,
            playWhenReady: Boolean,
        ) {
            if (playWhenReady) player.resume() else player.pause()
            player.playKept(fromMillis = null)
        }

        override fun closeRecorder() = player.closeRecorder()

        override fun play() = player.resume()

        override fun pause() = player.pause()

        override fun seekTo(positionMillis: Long) = player.playKept(positionMillis)

        override fun seekToLive() = player.playKept(fromMillis = null)

        override fun stop() {
            lag.forget()
            cancelReconnect()
            recovery.stopped()
            player.stop()
        }

        override fun fail(failure: PlaybackFailure) {
            // The stream was stopped when the reconnect began: a failure now is the same one, told late.
            if (reconnect?.isActive == true) return
            lag.forget()
            player.stop()
            val wait = recovery.failed(failure)
            if (wait == null) {
                onFailed(failure)
            } else {
                reconnect =
                    scope.launch {
                        delay(wait)
                        requestStream()
                    }
            }
        }
    }

    private companion object {
        /** What a clock showing seconds needs. */
        val TICK = 500.milliseconds
        val SETTLE = 400.milliseconds
    }
}
