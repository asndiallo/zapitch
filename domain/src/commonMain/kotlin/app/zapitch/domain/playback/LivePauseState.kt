package app.zapitch.domain.playback

/** Whether live TV can be paused now, and whether it is. */
public data class LivePauseState(
    val available: Boolean = false,
    val paused: Boolean = false,
)
