package app.zapitch.tv.player

import app.zapitch.domain.playback.PlaybackFailure

sealed interface PlaybackStatus {
    data object Loading : PlaybackStatus

    data object Playing : PlaybackStatus

    data class Reconnecting(
        val attempt: Int,
    ) : PlaybackStatus

    data class Failed(
        val failure: PlaybackFailure,
    ) : PlaybackStatus
}
