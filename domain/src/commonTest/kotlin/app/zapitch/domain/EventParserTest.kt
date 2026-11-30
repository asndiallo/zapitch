package app.zapitch.domain

import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.SportsEvent
import app.zapitch.domain.model.TimePrecision
import app.zapitch.domain.sports.EventParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

class EventParserTest {
    private val now = Instant.parse("2026-11-29T18:00:00Z")

    private fun parse(
        name: String,
        category: String = "US| EVENTS PPV",
        group: String = "US",
    ): SportsEvent? = EventParser(now.toEpochMilliseconds()).parse(name, CatalogCategory("1", category, group))

    private fun assertEvent(
        name: String,
        start: String?,
        precision: TimePrecision?,
        teams: List<String>,
        sport: Sport,
        group: String = "US",
    ) {
        val event = assertNotNull(parse(name, "$group| EVENTS PPV", group), name)
        assertEquals(start, event.start?.let { Instant.fromEpochMilliseconds(it.epochMillis).toString() }, name)
        assertEquals(precision, event.start?.precision, name)
        assertEquals(teams, event.teams, name)
        assertEquals(sport, event.sport, name)
    }

    @Test
    fun timesWithAZoneAreExact() {
        assertEvent(
            "NEXT | REAL MURCIA VS UE SANT ANDREU | Sun 29 Nov 20:05 CET (ES) | 8K EXCLUSIVE | ES: TV FOOTBALL PPV 5",
            "2026-11-29T19:05:00Z",
            TimePrecision.Exact,
            listOf("REAL MURCIA", "UE SANT ANDREU"),
            Sport.Soccer,
        )
        assertEvent(
            "NEXT | UTA - JAZZ VS PHX - SUNS | Sun 29 Nov 19:00 -02 (BR) | 8K EXCLUSIVE | BR: NBA PASS PPV 4",
            "2026-11-29T21:00:00Z",
            TimePrecision.Exact,
            listOf("JAZZ", "SUNS"),
            Sport.Basketball,
        )
        assertEvent(
            "Next | Patriots @ Chargers | NFL Game Pass | 2026-11-29 | 21:05 (GMT) | 8K EXCLUSIVE | BE: DAZN PPV 3",
            "2026-11-29T21:05:00Z",
            TimePrecision.Exact,
            listOf("Patriots", "Chargers"),
            Sport.AmericanFootball,
        )
    }

    @Test
    fun timesWithoutAZoneUseTheChannelsCountry() {
        assertEvent(
            "Real Sociedad vs Sevilla @ Nov 29 20:50 :TeliaPlay SE  71",
            "2026-11-29T19:50:00Z",
            TimePrecision.Approximate,
            listOf("Real Sociedad", "Sevilla"),
            Sport.Soccer,
            "SWEDEN",
        )
        assertEvent(
            "US (Peacock 013) | Lakers vs. Rockets (2026-11-30 19:00:05)",
            "2026-12-01T00:00:00Z",
            TimePrecision.Approximate,
            listOf("Lakers", "Rockets"),
            Sport.Basketball,
        )
        assertEvent(
            "AU (STAN 25) | Aston Villa v Everton  Premier League Matchweek 13 2026/2027 (2026-12-03 06:00:00)",
            "2026-12-02T19:00:00Z",
            TimePrecision.Approximate,
            listOf("Aston Villa", "Everton"),
            Sport.Soccer,
            "US",
        )
        assertEvent(
            "Memphis Grizzlies vs Los Angeles Lakers @ Nov 29 6:00 PM :NBA  02",
            "2026-11-29T23:00:00Z",
            TimePrecision.Approximate,
            listOf("Memphis Grizzlies", "Los Angeles Lakers"),
            Sport.Basketball,
        )
    }

    @Test
    fun readsClockTimesIncludingMixedNotation() {
        assertEvent(
            "UEFA | 31 - Freiburg vs Twente 20:00pm",
            "2026-11-29T20:00:00Z",
            TimePrecision.Undated,
            listOf("Freiburg", "Twente"),
            Sport.Soccer,
            "UK",
        )
        assertEvent(
            "NHL | 01 - 2pm Wild @ Blackhawks",
            "2026-11-29T19:00:00Z",
            TimePrecision.Undated,
            listOf("Wild", "Blackhawks"),
            Sport.Hockey,
        )
        assertEvent(
            "Rugby 13 : Dolphins vs Raiders 5:00am Tue",
            "2026-12-01T05:00:00Z",
            TimePrecision.Undated,
            listOf("Dolphins", "Raiders"),
            Sport.Rugby,
            "UK",
        )
    }

    @Test
    fun aMislabelledGmtIsApproximateAndMidnightMeansUnknown() {
        assertEvent(
            "End | Falcons vs. Vikings | all | 29-11-2026 | 19:00 (GMT) | 8K EXCLUSIVE | US: SOCCER PPV 20",
            "2026-11-29T19:00:00Z",
            TimePrecision.Approximate,
            listOf("Falcons", "Vikings"),
            Sport.AmericanFootball,
        )
        assertNull(
            parse("End | Sint-Truiden vs. Genk | all | 29-11-2026 | 00:00 (GMT) | 8K EXCLUSIVE | FR: SOCCER PPV 1"),
        )
    }

    @Test
    fun withoutATimeOnlyLiveEventsCount() {
        assertEvent(
            "Live | Celta Vigo - Villarreal | LALIGA | 8K EXCLUSIVE | DE: DAZN PPV 1",
            null,
            null,
            listOf("Celta Vigo", "Villarreal"),
            Sport.Soccer,
            "DE",
        )
        assertNull(parse("Ice Hockey: Furuset vs Vålerenga :Tv2Play NO  36"))
    }

    @Test
    fun ignoresOldPlaceholderAndEmptyEntries() {
        listOf(
            "Chattanooga vs Austin Peay @ Nov 19 4:00 PM :Disney+ USA  94",
            "US (BTN+ 074) | Volleyball: #6 Princeton vs. #2 NJIT (2026-04-23 16:20:30)",
            "(Apple) (MLS) 045 |  (2098-12-31 08:00:13)",
            "CA (SN+ 042) |  (2026-11-30 08:00:17)",
            "NHL | 03 -",
        ).forEach { assertNull(parse(it), it) }
    }

    @Test
    fun onlySportsCategoriesHaveEvents() {
        assertNull(parse("News at 7pm vs Weather", category = "US| NEWS", group = "US"))
    }

    @Test
    fun stripsLeaguesRanksAndServiceNames() {
        assertEquals(
            listOf("BRIGHTON", "NEWCASTLE"),
            parse("NEXT | PREMIER LEAGUE BRIGHTON - NEWCASTLE | Sun 29 Nov 20:55 CET (NL) | X", "NL| PPV", "NL")?.teams,
        )
        assertEquals(
            listOf("Washington", "Indiana"),
            parse(
                "#5 Washington vs #1 Indiana (Third Round) @ Nov 30 1:00 AM :Disney+ SE  28",
                "SWEDEN PPV",
                "SWEDEN",
            )?.teams,
        )
        assertEquals(
            "Furman vs. Troy",
            parse("US (ESPN+ 398) | ESPN+: Furman vs. Troy (Furman vs. Troy) (2026-12-01 19:03:15)")?.title,
        )
    }

    @Test
    fun picksTheYearAroundNewYear() {
        val newYearsEve = Instant.parse("2026-12-31T22:00:00Z").toEpochMilliseconds()
        val event =
            EventParser(
                newYearsEve,
            ).parse("A Team vs B Team @ Jan 1 1:00 PM :X 1", CatalogCategory("1", "UK| PPV", "UK"))
        assertEquals(
            "2027-01-01T13:00:00Z",
            event?.start?.let { Instant.fromEpochMilliseconds(it.epochMillis).toString() },
        )
    }
}
