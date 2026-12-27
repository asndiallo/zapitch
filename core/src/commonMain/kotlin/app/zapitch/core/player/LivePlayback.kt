package app.zapitch.core.player

import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.StreamLocation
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

/**
 * Live TV in a [StreamPlayer]: plays each stream [streams] asks for, asks for it again with [requestStream] when
 * [recovery] says a failure is worth it, and tells [onFailed] of one that isn't, so another quality can be tried.
 * What to do with a stream is [LiveSession]'s to say; nothing is kept to be paused. A refusal that
 * may be the provider still counting our last stream is left to [LagRetries].
 *
 * Lives on [scope]'s thread, which is the one [player] reports on.
 */
public class LivePlayback(
    private val player: StreamPlayer,
    streams: Flow<StreamRequest?>,
    private val requestStream: () -> Unit,
    private val onFailed: (PlaybackFailure) -> Unit,
    private val scope: CoroutineScope,
    time: TimeSource = TimeSource.Monotonic,
    private val recovery: PlaybackRecovery = PlaybackRecovery(),
) : StreamEvents {
    private val session = LiveSession(LivePause.Off, Engine())
    private var lastOpened: Int? = null
    private var reconnect: Job? = null

    private val lag = LagRetries(scope, time)
    private val following = scope.launch { streams.collect(::follow) }

    public val status: StateFlow<PlaybackStatus> = recovery.status

    /** Whether it can be paused now, and whether it is: never, until live TV is kept to be paused. */
    public val pauseState: StateFlow<LivePauseState> = session.pause

    /** As the screen would, for the system's controls. Does nothing while it can't be paused. */
    public fun pause(): Unit = session.pause()

    public fun resume(): Unit = session.resume()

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

    /** Frees the provider connection for good. */
    public fun close() {
        following.cancel()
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

    private fun cancelReconnect() {
        reconnect?.cancel()
        reconnect = null
    }

    /** What [session] asks of the player. Never asked to keep a stream, since it's made with live pause off. */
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
        ) = session.notRecordable(recording)

        override fun playKept(
            recording: Long,
            playWhenReady: Boolean,
        ) = Unit

        override fun closeRecorder() = Unit

        override fun play() = player.resume()

        override fun pause() = player.pause()

        override fun seekTo(positionMillis: Long) = Unit

        override fun seekToLive() = Unit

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
}
