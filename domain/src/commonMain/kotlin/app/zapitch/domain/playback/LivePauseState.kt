package app.zapitch.domain.playback

/** What can be done with live TV now, and whether it's paused. */
public data class LivePauseState(
    val available: Boolean = false,
    val paused: Boolean = false,
    /** What plays is kept, so it can be gone back in. */
    val rewindable: Boolean = false,
)
