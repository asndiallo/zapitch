package app.zapitch.domain.playback

/**
 * Measures a video's frame rate from the times of its frames, since most live streams don't declare it. The median gap
 * between frames ignores the odd late frame; gaps that are negative or over a second are jumps in the stream, not frames.
 */
public class FrameRateEstimate(
    private val frames: Int = 48,
) {
    private val gaps = LongArray(frames)
    private var count = 0
    private var lastUs = Long.MIN_VALUE

    /** Takes the next frame's time; returns the rate once enough frames are in, null before and after that. */
    public fun add(presentationTimeUs: Long): Float? {
        val gap = presentationTimeUs - lastUs
        lastUs = presentationTimeUs
        if (count >= frames || gap !in 1..MAX_GAP_US) return null
        gaps[count++] = gap
        if (count < frames) return null
        val median = gaps.sorted()[frames / 2]
        return StandardFrameRates.near(1_000_000f / median)
    }

    public fun reset() {
        count = 0
        lastUs = Long.MIN_VALUE
    }

    private companion object {
        const val MAX_GAP_US = 1_000_000L
    }
}
