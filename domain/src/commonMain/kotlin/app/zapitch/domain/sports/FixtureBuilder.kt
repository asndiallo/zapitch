package app.zapitch.domain.sports

import app.zapitch.domain.model.Broadcast
import app.zapitch.domain.model.EventTime
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.SportsEvent
import app.zapitch.domain.model.TimePrecision
import kotlin.math.abs

/** Brings the channels showing the same event together. */
public object FixtureBuilder {
    /** Channels start with a show before the match, and unmarked times can be an hour off. */
    private const val SAME_START_MILLIS = 100L * 60 * 1000

    private class Group(
        first: Broadcast,
    ) {
        val broadcasts = mutableListOf(first)
        val teams = first.event.teams.map(TeamNames::tokens)
        val start = first.event.datedStart()

        fun accepts(other: Broadcast): Boolean {
            val names = other.event.teams.map(TeamNames::tokens)
            return closeTo(other.event.datedStart()) &&
                if (teams.isEmpty() || names.isEmpty()) {
                    teams.isEmpty() && names.isEmpty() && title(this.broadcasts.first()) == title(other)
                } else {
                    sameSides(names) || sameSides(names.reversed())
                }
        }

        private fun sameSides(names: List<Set<String>>) = teams.zip(names).all { (a, b) -> TeamNames.same(a, b) }

        private fun closeTo(other: Long?): Boolean =
            if (start == null || other == null) true else abs(start - other) <= SAME_START_MILLIS

        private fun title(broadcast: Broadcast) = TeamNames.tokens(broadcast.event.title)
    }

    public fun build(broadcasts: List<Broadcast>): List<Fixture> {
        // A shared word is enough to compare, which avoids comparing everything with everything.
        val groupsByWord = HashMap<String, MutableList<Group>>()
        val groups = ArrayList<Group>()
        for (broadcast in broadcasts.sortedByDescending { it.event.datedStart() != null }) {
            val words = words(broadcast)
            val match = words.asSequence().flatMap { groupsByWord[it].orEmpty() }.firstOrNull { it.accepts(broadcast) }
            if (match != null) {
                match.broadcasts += broadcast
            } else {
                val group = Group(broadcast)
                groups += group
                words.forEach { groupsByWord.getOrPut(it) { mutableListOf() } += group }
            }
        }
        return groups.map(::fixture).sortedWith(compareBy({ it.start?.epochMillis ?: Long.MAX_VALUE }, { it.title }))
    }

    private fun words(broadcast: Broadcast): Set<String> =
        broadcast.event.teams
            .ifEmpty { listOf(broadcast.event.title) }
            .flatMap(TeamNames::tokens)
            .toSet()

    private fun fixture(group: Group): Fixture {
        val events = group.broadcasts.map { it.event }
        val sport =
            events
                .map { it.sport }
                .filter { it != Sport.Other }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key ?: Sport.Other
        val shown = shownEvent(events, group)
        return Fixture(
            id =
                group.broadcasts
                    .first()
                    .channel.key
                    .let { "${it.source.value}-${it.id}" },
            title = if (shown.teams.size == 2) shown.teams.joinToString(" – ") else shown.title,
            teams = shown.teams,
            sport = sport,
            start = bestStart(events.mapNotNull { it.start }),
            channels = group.broadcasts.map { it.channel }.distinctBy { it.key },
        )
    }

    /** Mixed case reads better than capitals, and the shortest form has the least clutter. Home stays first. */
    private fun shownEvent(
        events: List<SportsEvent>,
        group: Group,
    ): SportsEvent =
        events.minWith(
            compareBy(
                { it.teams.isEmpty() },
                { it.teams.isNotEmpty() && !TeamNames.same(TeamNames.tokens(it.teams.first()), group.teams.first()) },
                { isCapitals(it) },
                { it.title.length },
            ),
        )

    private fun isCapitals(event: SportsEvent): Boolean {
        val name = event.teams.joinToString("").ifEmpty { event.title }
        return name == name.uppercase()
    }

    /**
     * The most precise times win. Exact ones differ because shows begin before the match, so the latest is closest to
     * the start. Unclear ones differ because some are in the wrong zone, so the middle one is the safest.
     */
    private fun bestStart(times: List<EventTime>): EventTime? {
        val best =
            times
                .groupBy { it.precision }
                .minByOrNull { it.key }
                ?.value
                .orEmpty()
                .sortedBy { it.epochMillis }
        return if (best.firstOrNull()?.precision ==
            TimePrecision.Exact
        ) {
            best.last()
        } else {
            best.getOrNull((best.size - 1) / 2)
        }
    }

    private fun SportsEvent.datedStart(): Long? = start?.takeIf { it.precision != TimePrecision.Undated }?.epochMillis
}
