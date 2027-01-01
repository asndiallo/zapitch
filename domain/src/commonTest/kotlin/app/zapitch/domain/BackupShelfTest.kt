package app.zapitch.domain

import app.zapitch.domain.usecase.BackupShelf
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupShelfTest {
    private val zone = TimeZoneContext.System.get("America/Chicago")
    private val shelf = BackupShelf("Living: Room/Mac", zone)

    private fun at(text: String): Long {
        val local = LocalDateTime.parse(text)
        return local.toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
    }

    private fun file(text: String) = shelf.fileName(at(text))

    @Test
    fun aFileIsNamedByTheDeviceAndItsOwnClock() {
        // Already the next day in UTC.
        assertEquals("Zapitch Living- Room-Mac 2026-12-28 19.05.zapitch", file("2026-12-28T19:05"))
    }

    @Test
    fun oldOnesThinOutToOneADayThenOneAMonth() {
        val now = at("2026-12-28T20:00")
        val kept =
            listOf(
                // The last two days, whole.
                "2026-12-28T19:00",
                "2026-12-28T18:00",
                "2026-12-27T09:00",
                "2026-12-27T08:00",
                // One a day.
                "2026-12-20T21:00",
                "2026-11-02T10:00",
                // One a month.
                "2026-09-30T10:00",
                "2025-01-05T10:00",
            ).map(::file)
        val gone = listOf("2026-12-20T09:00", "2026-11-02T08:00", "2026-09-29T10:00", "2025-01-04T10:00").map(::file)
        assertEquals(gone.toSet(), shelf.toDelete((kept + gone).shuffled(), now).toSet())
        assertEquals(emptyList(), shelf.toDelete(kept, now))
    }

    @Test
    fun onlyItsOwnFilesAreEverDeleted() {
        val now = at("2026-12-28T20:00")
        val others =
            listOf(
                "Zapitch 2026-01-01.zapitch",
                "Zapitch 2026-01-02.zapitch",
                "Zapitch Living- Room-Mac 2026-01-03 10.00 copy.zapitch",
                "Zapitch Living- Room-Mac 2026-13-45 10.00.zapitch",
                "Notes.txt",
                BackupShelf("Office", zone).fileName(at("2026-01-03T10:00")),
                BackupShelf("Office", zone).fileName(at("2026-01-03T11:00")),
            )
        assertEquals(emptyList(), shelf.toDelete(others, now))
    }

    @Test
    fun theNewestStaysHoweverOldAndSoDoesOneFromAClockAhead() {
        val now = at("2026-12-28T20:00")
        assertEquals(emptyList(), shelf.toDelete(listOf(file("2020-01-01T10:00")), now))
        assertEquals(emptyList(), shelf.toDelete(listOf(file("2027-05-01T10:00"), file("2027-05-01T11:00")), now))
    }

    @Test
    fun oneIsDueOnceItsTimeHasPassed() {
        val hour = 3_600_000L
        assertTrue(BackupShelf.isDue(last = null, every = hour, now = 5))
        assertFalse(BackupShelf.isDue(last = 10, every = hour, now = 10 + hour - 1))
        assertTrue(BackupShelf.isDue(last = 10, every = hour, now = 10 + hour))
        // The clock was set back.
        assertTrue(BackupShelf.isDue(last = 10 * hour, every = hour, now = hour))
    }
}
