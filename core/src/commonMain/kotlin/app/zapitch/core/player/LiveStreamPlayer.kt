package app.zapitch.core.player

import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.playback.KeptLive

/**
 * One that can also keep a live channel to be paused and gone back in: a recorder then holds the one connection, and
 * the player reads what it keeps. What happens to the recorder it tells its [RecorderEvents].
 */
public interface LiveStreamPlayer : StreamPlayer {
    /** Where playback is in what's kept, or null when nothing is. */
    public val kept: KeptLive?

    /** Lets go of the stream that plays, and has a recorder keep [location] from now on. */
    public fun record(
        location: StreamLocation,
        recording: Long,
    )

    /** Plays what's kept from about [fromMillis], or from what's live when that's null or later. */
    public fun playKept(fromMillis: Long?)

    /** Ends the recorder's connection and deletes what it kept. Nothing if there's none. */
    public fun closeRecorder()
}

/** What a [LiveStreamPlayer] tells of the recorder it was asked for, by its number. */
public interface RecorderEvents {
    /** It has something to play. */
    public fun keptReady(recording: Long)

    /** The stream isn't one it can keep, or there's no room. */
    public fun notRecordable(recording: Long)

    /** The connection failed, answered with [httpStatus] if there was one, or was dropped. */
    public fun recordingFailed(
        recording: Long,
        httpStatus: Int?,
    )
}
