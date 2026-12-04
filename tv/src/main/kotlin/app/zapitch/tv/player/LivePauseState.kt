package app.zapitch.tv.player

/** Whether live TV can be paused now, and whether it is. */
data class LivePauseState(
    val available: Boolean = false,
    val paused: Boolean = false,
)
