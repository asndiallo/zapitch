package app.zapitch.domain.playback

/** How fast films and episodes can play. One press moves to the next, and after the fastest comes the slower one. */
public object PlaybackSpeed {
    public const val NORMAL: Float = 1f

    /** Slowest first, as a menu lists them. */
    public val choices: List<Float> = listOf(0.75f, NORMAL, 1.25f, 1.5f, 2f)

    public fun after(speed: Float): Float =
        if (speed in choices) choices[(choices.indexOf(speed) + 1) % choices.size] else NORMAL
}
