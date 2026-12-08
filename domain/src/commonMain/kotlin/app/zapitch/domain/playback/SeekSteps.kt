package app.zapitch.domain.playback

/** Holding a key moves faster and faster. */
public object SeekSteps {
    private const val SECOND = 1_000L

    public fun next(
        from: Long,
        repeats: Int,
        forward: Boolean,
        durationMillis: Long,
    ): Long {
        val step =
            when {
                repeats < 5 -> 10 * SECOND
                repeats < 20 -> 30 * SECOND
                else -> 60 * SECOND
            }
        val target = if (forward) from + step else from - step
        return if (durationMillis > 0) target.coerceIn(0, durationMillis) else target.coerceAtLeast(0)
    }
}
