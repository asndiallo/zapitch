package app.zapitch.domain.playback

/** A picture size and refresh rate the TV can show. [id] is the platform's, to ask for it. */
public data class DisplayMode(
    val id: Int,
    val width: Int,
    val height: Int,
    val refreshRate: Float,
)
