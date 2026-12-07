package app.zapitch.core.player

import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.StreamLocation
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

/**
 * Live TV in a [StreamPlayer]: plays each stream [streams] asks for, asks for it again with [requestStream] when
 * [recovery] says a failure is worth it, and tells [onFailed] of one that isn't, so another quality can be tried.
 * What to do with a stream is [LiveSession]'s to say; nothing is kept to be paused.
 *
 * Lives on [scope]'s thread, which is the one [player] reports on.
 */
public class LivePlayback(
    private val player: StreamPlayer,
    streams: Flow<StreamRequest?>,
    private val requestStream: () -> Unit,
    private val onFailed: (PlaybackFailure) -> Unit,
    private val scope: CoroutineScope,
    private val recovery: PlaybackRecovery = PlaybackRecovery(),
) {
    private val session = LiveSession(LivePause.Off, Engine())
    private var lastOpened: Int? = null
    private var reconnect: Job? = null
    private val following = scope.launch { streams.collect(::follow) }

    public val status: StateFlow<PlaybackStatus> = recovery.status

    /** Playing, or carrying on after waiting for more. */
    public fun ready(): Unit = recovery.ready()

    public fun buffering(): Unit = recovery.buffering()

    /** A live stream that ends has been dropped by the server. */
    public fun ended(): Unit = session.ended()

    /** The stream failed, answered with [httpStatus] if there was one; [notVideo] when what arrived isn't video. */
    public fun failed(
        httpStatus: Int?,
        notVideo: Boolean,
    ) {
        val failure = if (notVideo) PlaybackFailure.NotVideo else PlaybackFailure.of(httpStatus)
        session.failed(failure, unknownContainer = false)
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
            player.open(location)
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

        override fun seekToLive() = Unit

        override fun stop() {
            cancelReconnect()
            recovery.stopped()
            player.stop()
        }

        override fun fail(failure: PlaybackFailure) {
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
