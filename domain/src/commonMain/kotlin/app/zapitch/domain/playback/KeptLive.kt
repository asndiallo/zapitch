package app.zapitch.domain.playback

/**
 * Where playback is in the live TV that's kept, all counted from when the recording began: from [oldestMillis], the
 * earliest still kept, to [newestMillis], what's live.
 */
public data class KeptLive(
    val oldestMillis: Long,
    val positionMillis: Long,
    val newestMillis: Long,
) {
    public val behindMillis: Long get() = (newestMillis - positionMillis).coerceAtLeast(0)

    /**
     * Far enough behind to say so. Live itself plays two to four seconds late, so saying it any sooner would show
     * someone who never went back a button that comes and goes. One press of back is always enough.
     */
    public val isBehind: Boolean get() = behindMillis >= BEHIND_MILLIS

    /** Where a press of back or forward leads from [from], faster the longer it's held, never past what's kept. */
    public fun skip(
        from: Long,
        repeats: Int,
        forward: Boolean,
    ): Long =
        SeekSteps
            .next(from, repeats, forward, newestMillis)
            .coerceIn(oldestMillis, newestMillis.coerceAtLeast(oldestMillis))

    private companion object {
        const val BEHIND_MILLIS = 8_000L
    }
}
