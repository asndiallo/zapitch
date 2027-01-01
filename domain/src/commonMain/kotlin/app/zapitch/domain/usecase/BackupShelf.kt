package app.zapitch.domain.usecase

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.format.char
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * The backups a device makes by itself in one folder, told apart by their names: a folder in the cloud can change a
 * file's own dates, and hold the backups of other devices and those made by hand, which are never touched.
 */
public class BackupShelf(
    device: String,
    private val zone: TimeZone = TimeZoneContext.System.currentTimeZone(),
) {
    /** Neither mark can be in a file's name. */
    private val start = "Zapitch ${device.replace('/', '-').replace(':', '-')} "

    public fun fileName(madeAtMillis: Long): String =
        start + minute.format(Instant.fromEpochMilliseconds(madeAtMillis).toLocalDateTime(zone)) + END

    /**
     * Of [files], those no longer needed: every one is kept for two days, then the last of each day for 60 days, then
     * the last of each month for good. So whatever went wrong, and whenever it's noticed, there's one from before.
     */
    public fun toDelete(
        files: List<String>,
        nowMillis: Long,
    ): List<String> {
        val dated = files.mapNotNull { file -> madeAt(file)?.let { file to it } }
        val age = { at: LocalDateTime ->
            nowMillis - at.toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()
        }
        return dated
            .filter { (_, at) -> age(at) > ALL_FOR }
            .groupBy { (_, at) ->
                if (age(at) <= DAILY_FOR) at.date.toString() else "${at.year}-${at.month}"
            }.values
            .flatMap { same -> same.sortedBy { it.second }.dropLast(1) }
            .map { it.first }
    }

    private fun madeAt(file: String): LocalDateTime? =
        file
            .takeIf { it.startsWith(start) && it.endsWith(END) && it.length > start.length + END.length }
            ?.let { minute.parseOrNull(it.substring(start.length, it.length - END.length)) }

    public companion object {
        private const val END = ".zapitch"
        private const val DAY = 86_400_000L
        private const val ALL_FOR = 2 * DAY
        private const val DAILY_FOR = 60 * DAY

        private val minute =
            LocalDateTime.Format {
                year()
                char('-')
                monthNumber()
                char('-')
                day()
                char(' ')
                hour()
                char('.')
                minute()
            }

        /** Also when [last] is ahead, since a clock that was wrong would otherwise put them off. */
        public fun isDue(
            last: Long?,
            every: Long,
            now: Long,
        ): Boolean = last == null || last > now || now - last >= every
    }
}
