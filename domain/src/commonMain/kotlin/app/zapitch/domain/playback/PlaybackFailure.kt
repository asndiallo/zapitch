package app.zapitch.domain.playback

public enum class PlaybackFailure(
    public val retryable: Boolean,
) {
    /** Often means the provider's connection limit is reached. */
    Refused(retryable = false),
    NotFound(retryable = false),
    ServerError(retryable = true),
    Interrupted(retryable = true),

    /** This TV can't decode it. Asking again can't help, but another quality may play. */
    Unplayable(retryable = false),

    /**
     * The provider sent something that isn't video, as many do for a channel that's down. It's no use asking again
     * at once, but another quality may play.
     */
    NotVideo(retryable = false),
    ;

    public companion object {
        private const val CONNECTION_LIMIT = 458
        private val refusedCodes = setOf(401, 403, CONNECTION_LIMIT)

        /** Classifies an HTTP status, or a dropped connection when there is none. */
        public fun of(httpStatus: Int?): PlaybackFailure =
            when (httpStatus) {
                null -> Interrupted
                in refusedCodes -> Refused
                404 -> NotFound
                else -> ServerError
            }
    }
}
