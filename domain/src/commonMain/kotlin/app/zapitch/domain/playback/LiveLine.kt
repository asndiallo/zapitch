package app.zapitch.domain.playback

/**
 * The line under a live channel: it runs from [startMillis] to [endMillis], times of day, and the rest are how far
 * along it things are, from 0 to 1.
 */
public data class LiveLine(
    val startMillis: Long,
    val endMillis: Long,
    /** How far back one can go: where the programme starts when nothing is kept. */
    val from: Float,
    val position: Float,
    val live: Float,
) {
    public companion object {
        /**
         * The programme's times, from [programmeStart] to [programmeEnd], stretched to hold what's watched when that's
         * from before it. Without a programme it holds what's kept, and there's none when nothing is.
         */
        public fun of(
            programmeStart: Long?,
            programmeEnd: Long?,
            nowMillis: Long,
            kept: KeptLive?,
        ): LiveLine? {
            val watched = nowMillis - (kept?.behindMillis ?: 0)
            val oldest = kept?.let { nowMillis - (it.newestMillis - it.oldestMillis).coerceAtLeast(0) }
            val start = programmeStart?.coerceAtMost(watched) ?: oldest ?: return null
            // A programme can run over: the line then ends at what's live.
            val end = maxOf(programmeEnd ?: nowMillis, nowMillis)
            val length = end - start
            if (length <= 0) return null

            fun along(millis: Long) = ((millis - start).toDouble() / length).toFloat().coerceIn(0f, 1f)
            return LiveLine(start, end, along(oldest ?: start), along(watched), along(nowMillis))
        }
    }
}
