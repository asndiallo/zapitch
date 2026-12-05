package app.zapitch.domain.playback

/**
 * A provider counts a connection as open for a moment after it has closed. Asked for the next stream at once, as on a
 * quick change of channel, it can refuse as if another device were watching, when the only other one was ours.
 */
public object ProviderLag {
    /** How long after our last stream let go a refusal may still be the provider counting it. */
    private const val WINDOW_MILLIS = 3_000L

    /** Short, so that a refusal that really is another device's is still told within seconds. */
    private val waits = listOf(300L, 700L, 1_500L)

    /**
     * How long to wait before each new try of a stream that failed with [failure], [sinceLetGoMillis] after our last
     * stream's connection closed (null when there was none). Empty when the failure is to be believed.
     */
    public fun waitsAfter(
        failure: PlaybackFailure,
        sinceLetGoMillis: Long?,
    ): List<Long> =
        if (failure == PlaybackFailure.Refused && sinceLetGoMillis != null && sinceLetGoMillis < WINDOW_MILLIS) {
            waits
        } else {
            emptyList()
        }
}
