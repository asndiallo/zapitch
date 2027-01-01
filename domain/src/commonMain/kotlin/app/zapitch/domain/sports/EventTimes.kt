package app.zapitch.domain.sports

import app.zapitch.domain.model.EventTime
import app.zapitch.domain.model.TimePrecision
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.time.Instant

/** Finds the start time in an event's name and what is left of the name without it. */
internal class EventTimes(
    private val nowEpochMillis: Long,
) {
    data class Found(
        val time: EventTime,
        val rest: String,
    )

    private val now = Instant.fromEpochMilliseconds(nowEpochMillis)

    /** [zone] is the channel's country, for times that don't say. */
    fun find(
        text: String,
        zone: TimeZone?,
    ): Found? = if (gmt.containsMatchIn(text)) dateThenGmt(text) else readers.firstNotNullOfOrNull { it(text, zone) }

    private val readers: List<(String, TimeZone?) -> Found?> =
        // Times written with their own zone don't need the channel's.
        listOf({ text, _ -> weekdayWithZone(text) }, ::isoInBrackets, ::isoAfterAt, ::monthDayAfterAt, ::clockOnly)

    /** `| Sun 29 Nov 14:00 EST (US) |` */
    private fun weekdayWithZone(text: String): Found? {
        val m = weekday.find(text) ?: return null
        val (day, month, hour, minute, zoneName) = m.destructured
        val offset = Countries.offset(zoneName)?.asTimeZone() ?: return null
        val date = nearestYear(month, day.toInt()) ?: return null
        return found(text, m, date, time(hour, minute) ?: return null, offset, TimePrecision.Exact)
    }

    /** `| 29-11-2026 | 21:30 (GMT) |` or `| 2026-11-29 | 17:00 (GMT) |` */
    private fun dateThenGmt(text: String): Found? {
        val m = gmt.find(text) ?: return null
        val (written, hour, minute) = m.destructured
        val parts = written.split('-').map { it.toInt() }
        val yearFirst = parts[0] > 31
        val date = if (yearFirst) date(parts[0], parts[1], parts[2]) else date(parts[2], parts[1], parts[0])
        // Lists that write the day first print "GMT" on times that aren't, and midnight when they don't know.
        if (!yearFirst && hour.toInt() == 0 && minute.toInt() == 0) return null
        return found(
            text,
            m,
            date ?: return null,
            time(hour, minute) ?: return null,
            TimeZone.UTC,
            if (yearFirst) TimePrecision.Exact else TimePrecision.Approximate,
        )
    }

    /** `(2026-12-14 18:30:05)` */
    private fun isoInBrackets(
        text: String,
        zone: TimeZone?,
    ): Found? = iso(text, isoBrackets.find(text), zone)

    /** `@ 2026-11-29 22:20:00` */
    private fun isoAfterAt(
        text: String,
        zone: TimeZone?,
    ): Found? = iso(text, isoAt.find(text), zone)

    private fun iso(
        text: String,
        match: MatchResult?,
        zone: TimeZone?,
    ): Found? {
        val (year, month, day, hour, minute) = match?.destructured ?: return null
        val date = date(year.toInt(), month.toInt(), day.toInt()) ?: return null
        return found(
            text,
            match,
            date,
            time(hour, minute) ?: return null,
            zone ?: return null,
            TimePrecision.Approximate,
        )
    }

    /** `@ Nov 29 3:00 PM` or `@ Nov 29 17:30` */
    private fun monthDayAfterAt(
        text: String,
        zone: TimeZone?,
    ): Found? {
        val m = monthDay.find(text) ?: return null
        val (month, day, hour, minute, half) = m.destructured
        val date = nearestYear(month, day.toInt()) ?: return null
        return found(
            text,
            m,
            date,
            time(hour, minute, half) ?: return null,
            zone ?: return null,
            TimePrecision.Approximate,
        )
    }

    /** `7pm`, `2:05pm` or `19:00`, meaning today, or the next weekday named after it. */
    private fun clockOnly(
        text: String,
        zone: TimeZone?,
    ): Found? {
        if (zone == null) return null
        // A bare number is a channel number, not a time.
        val m = clock.findAll(text).firstOrNull { it.groupValues[2].isNotEmpty() || it.groupValues[3].isNotEmpty() }
        val (hour, minute, half, weekdayName) = m?.destructured ?: return null
        val today = now.toLocalDateTime(zone).date
        val ahead = if (weekdayName.isEmpty()) 0 else daysUntil(today, weekdayName) ?: return null
        val date = today.plus(ahead, DateTimeUnit.DAY)
        return found(
            text,
            m,
            date,
            time(hour, minute.ifEmpty { "0" }, half) ?: return null,
            zone,
            TimePrecision.Undated,
        )
    }

    private fun found(
        text: String,
        match: MatchResult,
        date: LocalDate,
        time: LocalTime,
        zone: TimeZone,
        precision: TimePrecision,
    ): Found {
        val start = LocalDateTime(date, time).toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE)
        return Found(EventTime(start.toEpochMilliseconds(), precision), text.replaceRange(match.range, " | "))
    }

    /** `20:00pm` is common, so an hour past 12 wins over am or pm. */
    private fun time(
        hour: String,
        minute: String,
        half: String = "",
    ): LocalTime? {
        val written = hour.toInt()
        val actual =
            when {
                written > 12 -> written
                half.equals("pm", ignoreCase = true) -> written % 12 + 12
                half.equals("am", ignoreCase = true) -> written % 12
                else -> written
            }
        return if (actual in 0..23 && minute.toInt() in 0..59) LocalTime(actual, minute.toInt()) else null
    }

    private fun date(
        year: Int,
        month: Int,
        day: Int,
    ): LocalDate? =
        if (month in 1..12 &&
            day in 1..31
        ) {
            runCatching { LocalDate(year, month, day) }.getOrNull()
        } else {
            null
        }

    /** Without a year, the date closest to now is meant. */
    private fun nearestYear(
        monthName: String,
        day: Int,
    ): LocalDate? {
        val month = MONTHS.indexOf(monthName.lowercase()) + 1
        val today = now.toLocalDateTime(TimeZone.UTC).date
        return (today.year - 1..today.year + 1)
            .mapNotNull { date(it, month, day) }
            .minByOrNull { abs(it.toEpochDays() - today.toEpochDays()) }
    }

    private fun daysUntil(
        today: LocalDate,
        weekdayName: String,
    ): Int? {
        val wanted = WEEKDAYS.indexOf(weekdayName.lowercase()).takeIf { it >= 0 } ?: return null
        return (wanted - today.dayOfWeek.ordinal).mod(WEEKDAYS.size)
    }

    private companion object {
        val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        val WEEKDAYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
        val ignoreCase = RegexOption.IGNORE_CASE
        val weekday =
            Regex(
                "\\|\\s*(?:mon|tue|wed|thu|fri|sat|sun) (\\d{1,2}) ([a-z]{3}) (\\d{1,2}):(\\d{2}) ([a-z]{2,4}|[+-]\\d{2})(?: \\([a-z]{2}\\))?",
                ignoreCase,
            )
        val gmt =
            Regex(
                "\\|\\s*(\\d{4}-\\d{2}-\\d{2}|\\d{2}-\\d{2}-\\d{4})\\s*\\|\\s*(\\d{1,2}):(\\d{2}) \\(GMT\\)",
                ignoreCase,
            )
        val isoBrackets = Regex("\\((\\d{4})-(\\d{2})-(\\d{2}) (\\d{2}):(\\d{2}):\\d{2}\\)")
        val isoAt = Regex("@ (\\d{4})-(\\d{2})-(\\d{2}) (\\d{2}):(\\d{2})(?::\\d{2})?")
        val monthDay = Regex("@ ([a-z]{3}) (\\d{1,2}) (\\d{1,2}):(\\d{2})(?: ?([ap]m))?", ignoreCase)
        val clock =
            Regex(
                "(?<![\\d:/])(\\d{1,2})(?::(\\d{2}))? ?([ap]m)?(?: (mon|tue|wed|thu|fri|sat|sun))?(?![\\w:/])",
                ignoreCase,
            )
    }
}
