package app.zapitch.data.guide

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * Reads times such as "20261129203000 +0100". Seconds and zone may be missing, and no zone means UTC. Without regular
 * expressions, because a guide has hundreds of thousands of times and Android keeps native memory for every match.
 */
internal object XmltvTime {
    private const val MINUTE_MILLIS = 60_000L
    private const val WITHOUT_SECONDS = 12
    private const val WITH_SECONDS = 14
    private const val OFFSET_DIGITS = 4
    private val utc = setOf("", "Z", "UTC", "GMT")

    fun parse(text: String?): Long? {
        val trimmed = text?.trim() ?: return null
        val digits = trimmed.takeWhile { it in '0'..'9' }
        if (digits.length != WITHOUT_SECONDS && digits.length != WITH_SECONDS) return null
        val offset = offsetMinutes(trimmed.substring(digits.length).trim()) ?: return null
        val local = local(digits) ?: return null
        return local.toInstant(TimeZone.UTC).toEpochMilliseconds() - offset * MINUTE_MILLIS
    }

    private fun local(digits: String): LocalDateTime? {
        val number = { from: Int, to: Int -> digits.substring(from, to).toInt() }
        val seconds = if (digits.length == WITH_SECONDS) number(12, 14) else 0
        return try {
            LocalDateTime(number(0, 4), number(4, 6), number(6, 8), number(8, 10), number(10, 12), seconds)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun offsetMinutes(zone: String): Int? {
        if (zone in utc) return 0
        val sign =
            when (zone.first()) {
                '+' -> 1
                '-' -> -1
                else -> return null
            }
        val digits = zone.drop(1).replace(":", "")
        if (digits.length != OFFSET_DIGITS || digits.any { it !in '0'..'9' }) return null
        return sign * (digits.take(2).toInt() * 60 + digits.drop(2).toInt())
    }
}
