package app.zapitch.domain.model

/** Marks a channel as one quality of a station. Channels of a source with the same [stem] are the same station. */
public data class Variant(
    val stem: String,
    val label: String,
    val rank: Int,
)
