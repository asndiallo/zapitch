package app.zapitch.domain.port

import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.LiveSession
import app.zapitch.domain.playback.PlaybackFailure

/**
 * What a platform's player and live recorder do when [LiveSession] says so. It holds at most one provider connection:
 * each call that connects lets go of the last one first. Called on the thread the session is driven from.
 */
public interface LiveEngine {
    /** Plays [location] from the provider, read as an HLS playlist when [asHls]. */
    public fun playDirectly(
        location: StreamLocation,
        asHls: Boolean,
    )

    /**
     * Lets go of the provider and has a recorder keep [location]. What happens to it is told to the session with
     * [recording], so that news of a recorder since replaced is ignored.
     */
    public fun record(
        location: StreamLocation,
        recording: Long,
    )

    /** Plays what recorder [recording] keeps, from what's live, starting only if [playWhenReady]. */
    public fun playKept(
        recording: Long,
        playWhenReady: Boolean,
    )

    /** Ends the recorder's connection and deletes what it kept. Nothing if there's none. */
    public fun closeRecorder()

    public fun play()

    public fun pause()

    /** Moves to [positionMillis] in what the recorder keeps, or to what's live when that's later. */
    public fun seekTo(positionMillis: Long)

    /** Moves to what's live in what the recorder keeps. */
    public fun seekToLive()

    /** Frees the provider connection. */
    public fun stop()

    /** Lets go of the stream after [failure], and asks for it again later if that helps. */
    public fun fail(failure: PlaybackFailure)
}
