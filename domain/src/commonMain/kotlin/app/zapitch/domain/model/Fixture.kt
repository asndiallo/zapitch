package app.zapitch.domain.model

/** A channel that says it shows an event. */
public data class Broadcast(
    val channel: Channel,
    val event: SportsEvent,
)

/** One event and every channel showing it. */
public data class Fixture(
    val id: String,
    val title: String,
    val teams: List<String>,
    val sport: Sport,
    /** Null when a channel only says it's on now. */
    val start: EventTime?,
    val channels: List<Channel>,
)

/** What a profile wants to see first. */
public data class Follows(
    val teams: Set<String> = emptySet(),
    val sports: Set<Sport> = emptySet(),
) {
    val isEmpty: Boolean get() = teams.isEmpty() && sports.isEmpty()
}

public enum class FixtureWindow { LiveNow, Today, Upcoming }

/** An event has no picture of its own, so it's shown by a channel it's on. */
public val Fixture.logoUrl: String?
    get() = channels.firstNotNullOfOrNull { it.logoUrl }
