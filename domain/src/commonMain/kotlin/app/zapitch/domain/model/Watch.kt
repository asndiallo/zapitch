package app.zapitch.domain.model

/** Something that can be played from start to end: a movie, or one episode of a show. */
public data class PlayableKey(
    val title: TitleKey,
    /** Null for a movie. */
    val episode: Long? = null,
)

public data class Progress(
    val positionMillis: Long,
    val durationMillis: Long,
) {
    /** The credits count as finished. */
    val finished: Boolean get() = durationMillis > 0 && positionMillis >= durationMillis * FINISHED_PERCENT / 100

    /** Too short to be worth resuming. */
    val started: Boolean get() = positionMillis >= STARTED_MILLIS

    val fraction: Float get() = if (durationMillis > 0) positionMillis.toFloat() / durationMillis else 0f

    private companion object {
        const val FINISHED_PERCENT = 93
        const val STARTED_MILLIS = 30_000L
    }
}

/** Something to go on with, described without asking the provider. */
public data class ContinueItem(
    val playable: PlayableKey,
    val name: String,
    val posterUrl: String?,
    /** Set for an episode. */
    val season: Int? = null,
    val number: Int? = null,
    val progress: Progress,
    /** A wide picture, once its details have been read. */
    val backdropUrl: String? = null,
    /** Zero for one that wasn't read from what's stored. */
    val watchedAtEpochMillis: Long = 0,
)
