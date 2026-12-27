package app.zapitch.domain.playback

/** How fast films and episodes can play. One press moves to the next, and after the fastest comes the slower one. */
public object PlaybackSpeed {
    public const val NORMAL: Float = 1f

    private val choices = listOf(NORMAL, 1.25f, 1.5f, 2f, 0.75f)

    public fun after(speed: Float): Float = choices[(choices.indexOf(speed) + 1) % choices.size]
}
