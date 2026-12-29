package app.zapitch.domain.model

/** A profile that can still be brought back. */
public data class RemovedProfile(
    val id: SharedId,
    val name: String,
    val color: ProfileColor,
    val removedAtEpochMillis: Long,
)
