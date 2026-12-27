package app.zapitch.domain.playback

import app.zapitch.domain.model.LivePause
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.port.LiveEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How live TV is played and paused, whatever plays it. To be paused, a channel is kept by a recorder, which then holds
 * the one provider connection while the player reads what it kept. With [LivePause.Always] it's kept from the start;
 * with [LivePause.WhenPaused] only from the first pause until going live again; with [LivePause.Off] never.
 *
 * Driven from one thread, the one [engine] is called on.
 */
public class LiveSession(
    /** Changed, it counts from the next stream opened. */
    public var livePause: LivePause,
    private val engine: LiveEngine,
) {
    private var current: StreamLocation? = null
    private var triedAsHls = false

    /** The recorder that holds the connection, if one does. */
    private var recording: Long? = null
    private var recordings = 0L

    private val _pause = MutableStateFlow(LivePauseState())
    public val pause: StateFlow<LivePauseState> = _pause.asStateFlow()

    /** Whether what plays is what a recorder keeps, rather than the provider's stream. */
    public val keeping: Boolean get() = recording != null

    /** Plays [location] afresh. */
    public fun open(location: StreamLocation) {
        current = location
        triedAsHls = false
        closeRecorder()
        _pause.value = LivePauseState(available = livePause == LivePause.WhenPaused)
        if (livePause == LivePause.Always) record(location) else engine.playDirectly(location, asHls = false)
    }

    /** Frees the provider connection, for example while the next channel is being found. */
    public fun stop() {
        current = null
        closeRecorder()
        engine.stop()
        _pause.value = LivePauseState()
    }

    public fun togglePause() {
        if (_pause.value.paused) resume() else pause()
    }

    public fun pause() {
        val state = _pause.value
        val location = current
        if (!state.available || state.paused) return
        _pause.value = state.copy(paused = true)
        if (recording != null) {
            engine.pause()
        } else if (location != null) {
            // Kept from now on, so it carries on from about here.
            record(location)
        }
    }

    public fun resume() {
        _pause.value = _pause.value.copy(paused = false)
        // Played directly, it's paused only when another app took the sound.
        engine.play()
    }

    /** Moves within what's kept, playing or paused as it was. Nothing when what plays isn't kept. */
    public fun seekTo(positionMillis: Long) {
        if (_pause.value.rewindable) engine.seekTo(positionMillis)
    }

    /** Back to what's on now. Only kept while paused, it plays from the provider again and writes no more. */
    public fun goLive() {
        val location = current ?: return
        _pause.value = _pause.value.copy(paused = false)
        if (livePause == LivePause.WhenPaused) {
            closeRecorder()
            _pause.value = _pause.value.copy(rewindable = false)
            engine.playDirectly(location, asHls = false)
        } else {
            if (recording != null) engine.seekToLive()
            engine.play()
        }
    }

    /** Another app took the sound, or headphones went: paused as if asked, so play carries on. */
    public fun pausedFromOutside() {
        _pause.value = _pause.value.copy(paused = true)
    }

    /** A live stream that ends has been dropped by the server. */
    public fun ended(): Unit = recover(PlaybackFailure.Interrupted)

    /** The player failed with [failure]; [unknownContainer] when what arrived isn't a format it recognised. */
    public fun failed(
        failure: PlaybackFailure,
        unknownContainer: Boolean,
    ) {
        val location = current
        if (recording == null && location != null && !triedAsHls && unknownContainer) {
            // Many links hide that they're HLS playlists, so the address alone can't tell.
            triedAsHls = true
            engine.playDirectly(location, asHls = true)
        } else {
            recover(failure)
        }
    }

    /** Recorder [recording] has something to play. */
    public fun keptReady(recording: Long) {
        if (recording != this.recording) return
        engine.playKept(recording, playWhenReady = !_pause.value.paused)
        _pause.value = _pause.value.copy(available = true, rewindable = true)
    }

    /** The stream isn't one recorder [recording] can keep, or there's no room: it's played directly instead. */
    public fun notRecordable(recording: Long) {
        if (recording != this.recording) return
        // It has ended on its own; closing lets the engine forget it.
        closeRecorder()
        _pause.value = LivePauseState()
        current?.let { engine.playDirectly(it, asHls = false) }
    }

    public fun recordingFailed(
        recording: Long,
        failure: PlaybackFailure,
    ) {
        if (recording == this.recording) recover(failure)
    }

    private fun record(location: StreamLocation) {
        closeRecorder()
        val next = ++recordings
        recording = next
        engine.record(location, next)
    }

    private fun closeRecorder() {
        if (recording == null) return
        recording = null
        engine.closeRecorder()
    }

    private fun recover(failure: PlaybackFailure) {
        closeRecorder()
        _pause.value = _pause.value.copy(paused = false, rewindable = false)
        engine.fail(failure)
    }
}
