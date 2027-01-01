package app.zapitch.domain.sports

import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.FixtureWindow
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.TimePrecision
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Sorts fixtures into what's on now, later today, and after that, in the viewer's own time zone. */
public class FixtureBoard(
    private val zone: TimeZone = TimeZoneContext.System.currentTimeZone(),
) {
    public fun window(
        fixture: Fixture,
        nowEpochMillis: Long,
    ): FixtureWindow? {
        if (!isWorthShowing(fixture)) return null
        val start = fixture.start ?: return FixtureWindow.LiveNow
        val untilStart = start.epochMillis - nowEpochMillis
        val slack = if (start.precision == TimePrecision.Exact) 0L else APPROXIMATE_SLACK_MILLIS
        return when {
            untilStart <= EARLY_MILLIS && -untilStart <= durationOf(fixture.sport) + slack -> FixtureWindow.LiveNow
            untilStart <= 0 -> null
            dayOf(start.epochMillis) == dayOf(nowEpochMillis) -> FixtureWindow.Today
            else -> FixtureWindow.Upcoming
        }
    }

    /** Followed teams come first, then the order they start in. */
    public fun arrange(
        fixtures: List<Fixture>,
        follows: Follows,
    ): List<Fixture> = fixtures.sortedByDescending { followsTeam(it, follows) }

    public fun isForYou(
        fixture: Fixture,
        follows: Follows,
    ): Boolean = fixture.sport in follows.sports || followsTeam(fixture, follows)

    public fun followsTeam(
        fixture: Fixture,
        follows: Follows,
    ): Boolean = fixture.teams.any { team -> follows.teams.any { TeamNames.same(it, team) } }

    /** Without two sides, a team sport's entry is a studio show or a press conference. */
    private fun isWorthShowing(fixture: Fixture): Boolean =
        fixture.start?.precision != TimePrecision.Undated && (fixture.teams.size == 2 || fixture.sport !in teamSports)

    private fun dayOf(epochMillis: Long) = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(zone).date

    private fun durationOf(sport: Sport): Long =
        MINUTE_MILLIS *
            when (sport) {
                Sport.Soccer, Sport.Rugby -> 135
                Sport.Basketball, Sport.Hockey -> 165
                Sport.AmericanFootball, Sport.Baseball -> 210
                Sport.Golf, Sport.Cricket -> 360
                Sport.Tennis, Sport.Fighting, Sport.Motorsport, Sport.Other -> 180
            }

    private companion object {
        val teamSports =
            setOf(
                Sport.Soccer,
                Sport.Basketball,
                Sport.AmericanFootball,
                Sport.Hockey,
                Sport.Baseball,
                Sport.Rugby,
                Sport.Cricket,
            )
        const val MINUTE_MILLIS = 60_000L
        const val EARLY_MILLIS = 10 * MINUTE_MILLIS
        const val APPROXIMATE_SLACK_MILLIS = 45 * MINUTE_MILLIS
    }
}
