package app.zapitch.domain.playback

/** Backs off between attempts so a struggling provider isn't hammered. */
public class ReconnectPolicy(
    private val delaysMillis: List<Long> = listOf(1_000, 2_000, 4_000, 8_000),
) {
    public var attempt: Int = 0
        private set

    /** Delay before the next attempt, or null when it's time to give up. */
    public fun next(failure: PlaybackFailure): Long? {
        if (!failure.retryable) return null
        return delaysMillis.getOrNull(attempt)?.also { attempt++ }
    }

    public fun reset() {
        attempt = 0
    }
}
