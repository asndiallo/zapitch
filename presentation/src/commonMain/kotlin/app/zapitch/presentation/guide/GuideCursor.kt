package app.zapitch.presentation.guide

import app.zapitch.domain.model.Programme

/**
 * Where someone is in the grid: a row and a moment. Moving up or down keeps the moment, so programmes of any length
 * stay easy to follow.
 */
public data class GuideCursor(
    val row: Int = 0,
    val timeMillis: Long = 0,
    val windowStartMillis: Long = 0,
) {
    /** Null when there's nothing that way, so focus may leave the grid. */
    internal fun up(): GuideCursor? = if (row > 0) copy(row = row - 1) else null

    internal fun down(rows: Int): GuideCursor = copy(row = (row + 1).coerceAtMost((rows - 1).coerceAtLeast(0)))

    internal fun right(programmes: List<Programme>): GuideCursor =
        programmes.firstOrNull { it.startMillis > timeMillis }?.let { at(it.startMillis) } ?: this

    /** Null at what's on now, since the past can't be watched. */
    internal fun left(
        programmes: List<Programme>,
        nowMillis: Long,
    ): GuideCursor? {
        if (timeMillis <= nowMillis) return null
        val here = programmes.firstOrNull { it.isOn(timeMillis) }?.startMillis ?: timeMillis
        val previous = programmes.lastOrNull { it.startMillis < here && it.endMillis > nowMillis }
        return at(maxOf(previous?.startMillis ?: nowMillis, nowMillis))
    }

    /** To another day, where the window starts at the moment, as it does on opening the guide. */
    internal fun jumpTo(time: Long): GuideCursor = copy(timeMillis = time, windowStartMillis = halfHour(time))

    /** Time passes while the guide is open. */
    internal fun notBefore(nowMillis: Long): GuideCursor =
        copy(
            timeMillis = maxOf(timeMillis, nowMillis),
            windowStartMillis = maxOf(windowStartMillis, halfHour(nowMillis)),
        )

    private fun at(time: Long): GuideCursor {
        val windowStart =
            when {
                time < windowStartMillis -> halfHour(time)
                time >= windowStartMillis + WINDOW_MILLIS - STEP_MILLIS -> halfHour(time) - STEP_MILLIS
                else -> windowStartMillis
            }
        return copy(timeMillis = time, windowStartMillis = windowStart)
    }

    public companion object {
        public const val STEP_MILLIS: Long = 30L * 60 * 1000
        public const val WINDOW_MILLIS: Long = 4 * STEP_MILLIS

        private fun halfHour(time: Long): Long = time - time.mod(STEP_MILLIS)
    }
}
