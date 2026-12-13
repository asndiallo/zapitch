package app.zapitch.core.player

import app.zapitch.domain.model.StreamLocation

/**
 * A player that reads streams on its own, such as libmpv: it holds at most one provider connection, and opening a
 * stream lets go of the last one first. What happens to the stream it tells its [StreamEvents].
 */
public interface StreamPlayer {
    /** Plays [location] from [startAtMillis], always 0 for live TV. Any [pause] before it no longer counts. */
    public fun open(
        location: StreamLocation,
        startAtMillis: Long,
    )

    public fun resume()

    /** Also holds a stream that's still being opened, which then starts paused. */
    public fun pause()

    /** Lets go of the stream and its connection. */
    public fun stop()
}

/** One that can also move through a film or an episode. */
public interface TitlePlayer : StreamPlayer {
    /** Negative while it isn't known. */
    public val positionMillis: Long

    /** 0 while it isn't known. */
    public val durationMillis: Long

    public fun seekTo(positionMillis: Long)
}

/** What a [StreamPlayer] tells of the stream it was asked to open. */
public interface StreamEvents {
    /**
     * It opens the stream. A player that lets go of the last one first, as libmpv does, opens it later than it was
     * asked.
     */
    public fun opening()

    /** Playing, or carrying on after waiting for more. */
    public fun ready()

    public fun buffering()

    public fun ended()

    /** A stream that had connected has closed its connection, as far as this side knows. */
    public fun letGo()

    /** The stream failed, answered with [httpStatus] if there was one; [notVideo] when what arrived isn't video. */
    public fun failed(
        httpStatus: Int?,
        notVideo: Boolean,
    )
}
