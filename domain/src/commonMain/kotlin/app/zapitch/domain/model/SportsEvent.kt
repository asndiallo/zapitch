package app.zapitch.domain.model

public enum class Sport {
    Soccer,
    Basketball,
    AmericanFootball,
    Hockey,
    Baseball,
    Tennis,
    Fighting,
    Motorsport,
    Golf,
    Rugby,
    Cricket,
    Other,
}

/** How far an event's start can be trusted, best first. */
public enum class TimePrecision {
    Exact,

    /** No time zone was given, so it can be an hour or so off. */
    Approximate,

    /** Only a clock time. The name may be days old, so it needs another channel to confirm it. */
    Undated,
}

public data class EventTime(
    val epochMillis: Long,
    val precision: TimePrecision,
)

/** What an event channel says it shows. */
public data class SportsEvent(
    val title: String,
    /** The two sides of a match, or empty for events such as races. */
    val teams: List<String>,
    val sport: Sport,
    val start: EventTime?,
)
