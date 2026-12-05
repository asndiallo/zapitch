package app.zapitch.presentation.player

/**
 * What a player does with the stream a screen asks for. Each link is opened by one player only: a player made later, as
 * the app comes back after being left, asks for a new link, because a provider's links expire and a portal's work once.
 */
public enum class StreamStep {
    Stop,
    Open,
    AskAgain,
    ;

    public companion object {
        /** For [stream], given the number of the request this screen's players last opened. */
        public fun of(
            stream: StreamRequest?,
            lastOpened: Int?,
        ): StreamStep =
            when {
                stream == null -> Stop
                stream.number == lastOpened -> AskAgain
                else -> Open
            }
    }
}
