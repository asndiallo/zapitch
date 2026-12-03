package app.zapitch.data.m3u

import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * A recording's address, with placeholders for its times, in the forms players such as Kodi's IPTV Simple read:
 * `{utc}` or `${start}`, `{utcend}` or `${end}`, `{lutc}` or `${now}`, `{duration}` (or `{duration:60}` in minutes),
 * `{offset:N}`, `{Y}{m}{d}{H}{M}{S}`, and `{utc:Y-m-d}` style formats. Dates are in UTC, as Kodi has them.
 *
 * Built while loading, so scanned by hand: Android keeps native memory for every regular-expression match.
 */
internal object CatchUpTemplate {
    private const val SHIFT = "utc={utc}&lutc={lutc}"

    /** The template for a channel whose live stream is at [live], or null if [tags] don't make one. */
    fun of(
        tags: M3uCatchUpTags,
        live: String,
    ): String? {
        val source = tags.source
        return when (tags.type) {
            "default" -> source?.let { if ("://" in it) it else live + it }
            "append" -> source?.let { live + it }
            "shift", "timeshift" -> live + (if ('?' in live) "&" else "?") + SHIFT
            "flussonic", "flussonic-hls", "flussonic-ts", "fs" -> flussonic(live, ts = tags.type == "flussonic-ts")
            "xc" -> xtream(live)
            else -> null
        }
    }

    /** `host/channel/index.m3u8?token` becomes `host/channel/index-{utc}-{duration}.m3u8?token`; `mpegts`, a TS file. */
    private fun flussonic(
        live: String,
        ts: Boolean,
    ): String? {
        val path = live.substringBefore('?')
        val query = live.substring(path.length)
        val slash = path.lastIndexOf('/')
        if (slash <= path.indexOf("://") + 2) return null
        val folder = path.substring(0, slash)
        val file = path.substring(slash + 1)
        return when {
            ts || file == "mpegts" -> "$folder/timeshift_abs-{utc}.ts$query"
            file.endsWith(".m3u8") -> "$folder/${file.removeSuffix(".m3u8")}-{utc}-{duration}.m3u8$query"
            else -> null
        }
    }

    /** An Xtream address, `host/[live/]user/password/id.ext`, becomes its `timeshift` one. */
    private fun xtream(live: String): String? {
        val scheme = live.indexOf("://")
        if (scheme < 0 || '?' in live) return null
        val hostEnd = live.indexOf('/', scheme + 3)
        if (hostEnd < 0) return null
        val parts = live.substring(hostEnd + 1).split('/').let { if (it.firstOrNull() == "live") it.drop(1) else it }
        if (parts.size != 3 || parts.any { it.isEmpty() }) return null
        val (user, password, file) = parts
        val id = file.substringBeforeLast('.')
        val extension = file.substringAfterLast('.', "ts")
        return "${live.substring(
            0,
            hostEnd,
        )}/timeshift/$user/$password/{duration:60}/{Y}-{m}-{d}:{H}-{M}/$id.$extension"
    }

    /** Fills in the placeholders of [template]; unknown ones stay as they are. */
    fun expand(
        template: String,
        startMillis: Long,
        endMillis: Long,
        nowMillis: Long,
    ): String {
        val start = startMillis / 1000
        val end = endMillis / 1000
        val now = nowMillis / 1000
        val out = StringBuilder(template.length + 32)
        var i = 0
        while (i < template.length) {
            val open = template.indexOf('{', i)
            val close = if (open < 0) -1 else template.indexOf('}', open)
            if (close < 0) {
                out.append(template, i, template.length)
                break
            }
            val dollar = open > i && template[open - 1] == '$'
            out.append(template, i, if (dollar) open - 1 else open)
            val token = template.substring(open + 1, close)
            val name = token.substringBefore(':')
            val argument = token.substringAfter(':', "").ifEmpty { null }
            val value =
                when (name) {
                    "utc", "start" -> time(start, argument)
                    "utcend", "end" -> time(end, argument)
                    "lutc", "now", "timestamp" -> time(now, argument)
                    "duration" -> ((end - start) / (argument?.toLongOrNull()?.takeIf { it > 0 } ?: 1)).toString()
                    "offset" -> ((now - start) / (argument?.toLongOrNull()?.takeIf { it > 0 } ?: 1)).toString()
                    "Y", "m", "d", "H", "M", "S" -> date(start, name)
                    else -> null
                }
            out.append(value ?: template.substring(if (dollar) open - 1 else open, close + 1))
            i = close + 1
        }
        return out.toString()
    }

    /** Seconds, or a date in [format] made of `Y m d H M S` and anything else as it is. */
    private fun time(
        seconds: Long,
        format: String?,
    ): String =
        format?.let { pattern ->
            pattern
                .map {
                    if (it in
                        "YmdHMS"
                    ) {
                        date(seconds, it.toString())
                    } else {
                        "$it"
                    }
                }.joinToString("")
        }
            ?: seconds.toString()

    private fun date(
        seconds: Long,
        field: String,
    ): String {
        val time = Instant.fromEpochSeconds(seconds).toLocalDateTime(TimeZone.UTC)
        val number =
            when (field) {
                "Y" -> return time.year.toString()
                "m" -> time.month.number
                "d" -> time.day
                "H" -> time.hour
                "M" -> time.minute
                else -> time.second
            }
        return number.toString().padStart(2, '0')
    }
}
