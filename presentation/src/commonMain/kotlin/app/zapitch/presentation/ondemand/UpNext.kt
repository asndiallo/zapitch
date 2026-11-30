package app.zapitch.presentation.ondemand

public object UpNext {
    private const val OFFERED_MILLIS = 45_000L

    /** Shorter than this, the offer would cover much of the episode. */
    private const val MIN_DURATION_MILLIS = 5 * 60_000L

    /** Whether to offer the next episode now, as the credits usually run. */
    public fun isDue(
        positionMillis: Long,
        durationMillis: Long,
    ): Boolean = durationMillis >= MIN_DURATION_MILLIS && durationMillis - positionMillis <= OFFERED_MILLIS
}
