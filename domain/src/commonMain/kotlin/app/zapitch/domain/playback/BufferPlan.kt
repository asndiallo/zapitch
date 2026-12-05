package app.zapitch.domain.playback

import app.zapitch.domain.model.Buffering

/**
 * How far ahead a player reads: it waits for [startMs] before playing, and for [resumeMs] after running dry, then keeps
 * between [minMs] and [maxMs] ahead, but never more than [MAX_BYTES].
 */
public data class BufferPlan(
    val minMs: Int,
    val maxMs: Int,
    val startMs: Int,
    val resumeMs: Int,
) {
    public companion object {
        /**
         * The most a player holds in memory, whatever the times say, because a TV gives an app little: at 20 Mbps it's
         * 16 seconds, at 5 Mbps over a minute.
         */
        public const val MAX_BYTES: Int = 40 * 1024 * 1024

        /** The most read ahead of what the TV keeps of a live channel. */
        private const val KEPT_AHEAD_MS = 10_000

        /** Read from the provider, as the person chose. */
        public fun streaming(buffering: Buffering): BufferPlan =
            when (buffering) {
                Buffering.Fast -> BufferPlan(minMs = 15_000, maxMs = 30_000, startMs = 1_000, resumeMs = 2_500)
                Buffering.Balanced -> BufferPlan(minMs = 30_000, maxMs = 50_000, startMs = 2_500, resumeMs = 5_000)
                Buffering.Stable -> BufferPlan(minMs = 30_000, maxMs = 60_000, startMs = 8_000, resumeMs = 10_000)
            }

        /**
         * Read from what the TV keeps of a live channel. It's on the TV's storage, so a few seconds ahead are enough,
         * even well behind live. Starting and waiting after running dry stay as chosen: at live, what's kept arrives no
         * faster than the provider sends it.
         */
        public fun kept(buffering: Buffering): BufferPlan {
            val chosen = streaming(buffering)
            val min = maxOf(chosen.startMs, chosen.resumeMs)
            return chosen.copy(minMs = min, maxMs = maxOf(min, KEPT_AHEAD_MS))
        }

        /** Films and episodes: Media3's own times, which suit files. */
        public val onDemand: BufferPlan = BufferPlan(minMs = 50_000, maxMs = 50_000, startMs = 1_000, resumeMs = 2_000)
    }
}
