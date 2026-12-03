package app.zapitch.domain.playback

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Picks the refresh rate that shows a frame rate without judder: a whole multiple of it, at the same picture size,
 * so 25 and 50 frames a second play at 50 Hz, and film at 24 Hz.
 */
public object DisplayModeChoice {
    /** Rates a TV gives as 59.94 Hz can be 59.94006, and some TVs have only 60 Hz for 59.94 content. */
    private val tolerances = listOf(0.0005f, 0.002f)

    /** Below this, menus look slow, so a higher multiple is preferred when there is one. */
    private const val COMFORTABLE_HZ = 47f

    /** The mode to switch to for [frameRate], or null to stay: the current one already shows it, or none does. */
    public fun forFrameRate(
        modes: List<DisplayMode>,
        current: DisplayMode,
        frameRate: Float,
    ): DisplayMode? {
        val sameSize = modes.filter { it.width == current.width && it.height == current.height }
        for (tolerance in tolerances) {
            val smooth = sameSize.filter { it.shows(frameRate, tolerance) }
            if (smooth.isEmpty()) continue
            if (smooth.any { it.id == current.id }) return null
            return smooth.filter { it.refreshRate >= COMFORTABLE_HZ }.minByOrNull { it.refreshRate }
                ?: smooth.maxBy { it.refreshRate }
        }
        return null
    }

    private fun DisplayMode.shows(
        frameRate: Float,
        tolerance: Float,
    ): Boolean {
        val ratio = refreshRate / frameRate
        val multiple = ratio.roundToInt()
        return multiple >= 1 && abs(ratio - multiple) / multiple < tolerance
    }
}
