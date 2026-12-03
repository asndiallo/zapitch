package app.zapitch.domain.playback

import kotlin.math.abs

/** Film and broadcast rates. A declared or measured rate is only trusted close to one of them. */
public object StandardFrameRates {
    private const val NTSC = 1000f / 1001
    private val all = listOf(24 * NTSC, 24f, 25f, 30 * NTSC, 30f, 48f, 50f, 60 * NTSC, 60f, 100f, 120 * NTSC, 120f)
    private const val TOLERANCE = 0.01f

    /** The standard rate [fps] is, or null if it's none, unknown or not a number. */
    public fun near(fps: Float): Float? {
        if (!(fps > 0)) return null
        val nearest = all.minBy { abs(it - fps) }
        return nearest.takeIf { abs(it - fps) / it < TOLERANCE }
    }
}
