package app.zapitch.domain.playback

public sealed interface PlaybackStatus {
    public data object Loading : PlaybackStatus

    public data object Playing : PlaybackStatus

    public data class Reconnecting(
        val attempt: Int,
    ) : PlaybackStatus

    public data class Failed(
        val failure: PlaybackFailure,
    ) : PlaybackStatus
}
