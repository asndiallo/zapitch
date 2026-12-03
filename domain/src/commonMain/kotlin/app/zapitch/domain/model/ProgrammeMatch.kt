package app.zapitch.domain.model

/** A programme found by its title, on one of the channels that show it. */
public data class ProgrammeMatch(
    val channel: ChannelKey,
    val programme: Programme,
)
