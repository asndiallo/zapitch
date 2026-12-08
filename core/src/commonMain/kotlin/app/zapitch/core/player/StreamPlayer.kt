package app.zapitch.core.player

import app.zapitch.domain.model.StreamLocation

/**
 * A player that reads streams on its own, such as libmpv: it holds at most one provider connection, and opening a
 * stream lets go of the last one first. What happens to the stream it tells [LivePlayback].
 */
public interface StreamPlayer {
    /** Plays [location] from the start. */
    public fun open(location: StreamLocation)

    public fun resume()

    public fun pause()

    /** Lets go of the stream and its connection. */
    public fun stop()
}
