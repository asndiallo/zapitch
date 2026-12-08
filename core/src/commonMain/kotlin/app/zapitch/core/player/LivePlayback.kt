package app.zapitch.core.player

import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.LivePauseState
import app.zapitch.domain.playback.LiveSession
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.PlaybackRecovery
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.domain.playback.ProviderLag
import app.zapitch.domain.port.LiveEngine
import app.zapitch.presentation.player.StreamRequest
import app.zapitch.presentation.player.StreamStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Live TV in a [StreamPlayer]: plays each stream [streams] asks for, asks for it again with [requestStream] when
 * [recovery] says a failure is worth it, and tells [onFailed] of one that isn't, so another quality can be tried.
 * What to do with a stream is [LiveSession]'s to say; nothing is kept to be paused. A refusal just after our last
 * stream let go is tried again as [ProviderLag] says, since the provider may still be counting that one.
 *
 * Lives on [scope]'s thread, which is the one [player] reports on.
 */
public class LivePlayback(
    private val player: StreamPlayer,
    streams: Flow<StreamRequest?>,
    private val requestStream: () -> Unit,
    private val onFailed: (PlaybackFailure) -> Unit,
    private val scope: CoroutineScope,
    private val time: TimeSource = TimeSource.Monotonic,
    private val recovery: PlaybackRecovery = PlaybackRecovery(),
) {
    private val session = LiveSession(LivePause.Off, Engine())
    private var lastOpened: Int? = null
    private var reconnect: Job? = null

    /** The stream the player was last asked to open, and the tries left if the provider is still counting the last. */
    private var opened: StreamLocation? = null
    private var lagWaits: ArrayDeque<Long>? = null
    private var lagRetry: Job? = null
    private var letGoAt: TimeMark? = null

    /** How long before [opened] was opened our last stream let go: a stream that fails also lets go, later. */
    private var openedSinceLetGo: Long? = null
    private val following = scope.launch { streams.collect(::follow) }

    public val status: StateFlow<PlaybackStatus> = recovery.status

    /** Whether it can be paused now, and whether it is: never, until live TV is kept to be paused. */
    public val pauseState: StateFlow<LivePauseState> = session.pause

    /** As the screen would, for the system's controls. Does nothing while it can't be paused. */
    public fun pause(): Unit = session.pause()

    public fun resume(): Unit = session.resume()

    /** Playing, or carrying on after waiting for more. */
    public fun ready(): Unit = recovery.ready()

    public fun buffering(): Unit = recovery.buffering()

    /** A live stream that ends has been dropped by the server. */
    public fun ended(): Unit = session.ended()

    /** A stream that had connected has closed its connection, as far as this side knows. */
    public fun letGo() {
        letGoAt = time.markNow()
    }

    /**
     * The player opens the stream it was asked for. A player that lets go of the last stream first, as libmpv does,
     * opens it later than it was asked, and how long before this our last stream let go is what a refusal is
     * measured by.
     */
    public fun opening() {
        openedSinceLetGo = letGoAt?.elapsedNow()?.inWholeMilliseconds
    }

    /** The stream failed, answered with [httpStatus] if there was one; [notVideo] when what arrived isn't video. */
    public fun failed(
        httpStatus: Int?,
        notVideo: Boolean,
    ) {
        val failure = if (notVideo) PlaybackFailure.NotVideo else PlaybackFailure.of(httpStatus)
        val location = opened
        val waits =
            lagWaits ?: ArrayDeque(ProviderLag.waitsAfter(failure, openedSinceLetGo))
        lagWaits = waits
        val wait = waits.removeFirstOrNull()
        if (failure == PlaybackFailure.Refused && location != null && wait != null) {
            lagRetry =
                scope.launch {
                    delay(wait)
                    player.open(location)
                }
        } else {
            session.failed(failure, unknownContainer = false)
        }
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

    private fun forgetOpened() {
        lagRetry?.cancel()
        lagRetry = null
        lagWaits = null
        opened = null
        openedSinceLetGo = null
    }

    /** What [session] asks of the player. Never asked to keep a stream, since it's made with live pause off. */
    private inner class Engine : LiveEngine {
        override fun playDirectly(
            location: StreamLocation,
            asHls: Boolean,
        ) {
            forgetOpened()
            opened = location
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
            forgetOpened()
            cancelReconnect()
            recovery.stopped()
            player.stop()
        }

        override fun fail(failure: PlaybackFailure) {
            // The stream was stopped when the reconnect began: a failure now is the same one, told late.
            if (reconnect?.isActive == true) return
            forgetOpened()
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
