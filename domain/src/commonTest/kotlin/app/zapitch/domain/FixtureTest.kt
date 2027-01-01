package app.zapitch.domain

import app.zapitch.domain.model.Broadcast
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.EventTime
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.FixtureWindow
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.SportsEvent
import app.zapitch.domain.model.StreamSpec
import app.zapitch.domain.model.TimePrecision
import app.zapitch.domain.model.logoUrl
import app.zapitch.domain.sports.FixtureBoard
import app.zapitch.domain.sports.FixtureBuilder
import app.zapitch.domain.sports.TeamNames
import kotlinx.datetime.TimeZoneContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class FixtureTest {
    private val now = Instant.parse("2026-11-29T18:00:00Z").toEpochMilliseconds()
    private val board = FixtureBoard(TimeZoneContext.System.get("America/Chicago"))
    private var nextId = 1L

    private fun broadcast(
        home: String,
        away: String,
        startsInMinutes: Int?,
        precision: TimePrecision = TimePrecision.Exact,
        sport: Sport = Sport.Soccer,
    ): Broadcast {
        val id = nextId++
        val start = startsInMinutes?.let { EventTime(now + it * 60_000L, precision) }
        return Broadcast(
            Channel(ChannelKey(SourceId(1), id), "C$id", null, null, 0, StreamSpec("x")),
            SportsEvent("$home vs $away", listOf(home, away), sport, start),
        )
    }

    private fun windowOf(broadcast: Broadcast) = board.window(FixtureBuilder.build(listOf(broadcast)).single(), now)

    @Test
    fun teamNamesMatchTheWayPeopleWriteThem() {
        listOf(
            "Brighton" to "Brighton & Hove Albion",
            "Man City" to "MANCHESTER CITY FC",
            "Atlético Madrid" to "ATLETICO MADRID",
            "Cavaliers" to "Cleveland Cavaliers",
            "FC Bayern München" to "Bayern Munchen",
        ).forEach { (a, b) -> assertTrue(TeamNames.same(a, b), "$a = $b") }
        listOf(
            "Manchester United" to "Manchester City",
            "Real Madrid" to "Real Sociedad",
            "Arsenal" to "Arsenal Women",
            "Barcelona" to "Barcelona B",
            "Norway" to "Norway U21",
        ).forEach { (a, b) -> assertFalse(TeamNames.same(a, b), "$a != $b") }
    }

    @Test
    fun oneMatchOnManyChannelsIsOneFixture() {
        val fixtures =
            FixtureBuilder.build(
                listOf(
                    broadcast("BRIGHTON", "NEWCASTLE", 30),
                    broadcast(
                        "Brighton & Hove Albion",
                        "Newcastle United",
                        60,
                        precision = TimePrecision.Approximate,
                        sport = Sport.Other,
                    ),
                    broadcast("Newcastle", "Brighton", 0, sport = Sport.Other),
                    broadcast("Brighton", "Newcastle", null),
                ),
            )
        val fixture = fixtures.single()
        assertEquals(4, fixture.channels.size)
        assertEquals(Sport.Soccer, fixture.sport)
        assertEquals(EventTime(now + 30 * 60_000L, TimePrecision.Exact), fixture.start)
        assertEquals("Brighton – Newcastle", fixture.title)
    }

    @Test
    fun anUnclearTimeIsTheMiddleOfWhatChannelsSay() {
        val starts = listOf(0, 0, 60)
        val fixture =
            FixtureBuilder.build(starts.map { broadcast("A1", "B1", it, TimePrecision.Approximate) }).single()
        assertEquals(now, fixture.start?.epochMillis)
    }

    @Test
    fun eventsWithoutATimeComeLast() {
        val fixtures = FixtureBuilder.build(listOf(broadcast("A1", "B1", null), broadcast("C1", "D1", 5)))
        assertEquals(listOf("C1 – D1", "A1 – B1"), fixtures.map { it.title })
    }

    @Test
    fun differentMatchesStayApart() {
        val fixtures =
            FixtureBuilder.build(
                listOf(
                    broadcast("Arsenal", "Chelsea", 0),
                    broadcast("Arsenal Women", "Chelsea Women", 0),
                    broadcast("Arsenal", "Chelsea", 60 * 24 * 3),
                    broadcast("Arsenal", "Leeds", 0),
                ),
            )
        assertEquals(4, fixtures.size)
        assertEquals(4, fixtures.map { it.id }.toSet().size)
    }

    @Test
    fun sortsIntoWindowsInTheViewersZone() {
        assertEquals(FixtureWindow.LiveNow, windowOf(broadcast("A1", "B1", -60)))
        assertEquals(FixtureWindow.LiveNow, windowOf(broadcast("A1", "B1", 5)))
        assertEquals(FixtureWindow.LiveNow, windowOf(broadcast("A1", "B1", null)))
        assertEquals(FixtureWindow.Today, windowOf(broadcast("A1", "B1", 60)))
        // 02:00 UTC is still the same evening in Chicago.
        assertEquals(FixtureWindow.Today, windowOf(broadcast("A1", "B1", 8 * 60)))
        assertEquals(FixtureWindow.Upcoming, windowOf(broadcast("A1", "B1", 13 * 60)))
        assertEquals(null, windowOf(broadcast("A1", "B1", -150)))
        assertEquals(
            FixtureWindow.LiveNow,
            windowOf(broadcast("A1", "B1", -150, precision = TimePrecision.Approximate)),
        )
        assertEquals(FixtureWindow.LiveNow, windowOf(broadcast("A1", "B1", -150, sport = Sport.AmericanFootball)))
    }

    @Test
    fun followedTeamsComeFirstAndCountAsForYou() {
        val fixtures =
            FixtureBuilder.build(listOf(broadcast("Leeds", "Everton", 10), broadcast("Arsenal FC", "Chelsea", 20)))
        val follows = Follows(teams = setOf("Arsenal"))
        assertEquals(
            listOf("Arsenal FC – Chelsea", "Leeds – Everton"),
            board.arrange(fixtures, follows).map { it.title },
        )
        assertEquals(1, fixtures.count { board.isForYou(it, follows) })
        assertEquals(2, fixtures.count { board.isForYou(it, Follows(sports = setOf(Sport.Soccer))) })
    }

    @Test
    fun aBareClockTimeNeedsAnotherChannelToConfirmIt() {
        val undated = broadcast("Ajax", "Thun", -30, TimePrecision.Undated)
        assertEquals(null, windowOf(undated))
        val confirmed = FixtureBuilder.build(listOf(undated, broadcast("Ajax", "FC Thun", -15))).single()
        assertEquals(2, confirmed.channels.size)
        assertEquals(FixtureWindow.LiveNow, board.window(confirmed, now))
    }

    @Test
    fun studioShowsAreNotMatchesButRacesAre() {
        fun show(sport: Sport): Fixture {
            val match = broadcast("A1", "B1", 0, sport = sport)
            return FixtureBuilder.build(listOf(match.copy(event = match.event.copy(teams = emptyList())))).single()
        }
        assertEquals(null, board.window(show(Sport.Soccer), now))
        assertEquals(FixtureWindow.LiveNow, board.window(show(Sport.Motorsport), now))
    }

    @Test
    fun anEventIsShownByTheFirstChannelThatHasALogo() {
        fun channel(
            id: Long,
            logo: String?,
        ) = Channel(ChannelKey(SourceId(1), id), "C$id", logo, null, 0, StreamSpec("$id"))

        fun fixture(vararg channels: Channel) =
            Fixture("f", "A – B", emptyList(), Sport.Soccer, null, channels.toList())
        assertEquals("two", fixture(channel(1, null), channel(2, "two"), channel(3, "three")).logoUrl)
        assertEquals(null, fixture(channel(1, null)).logoUrl)
    }
}
