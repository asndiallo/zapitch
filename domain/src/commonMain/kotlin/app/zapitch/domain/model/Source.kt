package app.zapitch.domain.model

/** One IPTV login and its channel list. The login itself is kept in the account vault. */
public data class Source(
    val id: SourceId,
    val name: String,
    val refreshedAtEpochMillis: Long,
)
