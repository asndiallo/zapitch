package app.zapitch.tv.player

import app.zapitch.domain.model.Buffering

internal data class BufferDurations(
    val minMs: Int,
    val maxMs: Int,
    val startMs: Int,
    val resumeMs: Int,
) {
    companion object {
        fun of(buffering: Buffering): BufferDurations =
            when (buffering) {
                Buffering.Fast -> BufferDurations(minMs = 15_000, maxMs = 30_000, startMs = 1_000, resumeMs = 2_500)
                Buffering.Balanced -> BufferDurations(minMs = 30_000, maxMs = 50_000, startMs = 2_500, resumeMs = 5_000)
                Buffering.Stable -> BufferDurations(minMs = 30_000, maxMs = 60_000, startMs = 8_000, resumeMs = 10_000)
            }
    }
}
