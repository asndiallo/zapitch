package app.zapitch.domain.model

/** What an entry on the device's own home screen opens, and whose place it goes on from. */
public data class HomeScreenLink(
    val profile: ProfileId,
    val playable: PlayableKey,
)

/** An entry the device's home screen holds. */
public data class HomeScreenEntry(
    /** The home screen's own number for it. */
    val id: Long,
    /** Null if another version wrote it in a way this one can't read. */
    val link: HomeScreenLink?,
    val watchedAtEpochMillis: Long,
    /** The person took it off the home screen. */
    val dismissed: Boolean,
)
