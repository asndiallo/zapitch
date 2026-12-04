package app.zapitch.domain

import app.zapitch.domain.timeshift.SegmentSink
import app.zapitch.domain.timeshift.TsSegmenter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TsSegmenterTest {
    private class Recorded(
        val startMicros: Long,
        var bytes: ByteArray = ByteArray(0),
        var durationMillis: Long? = null,
    )

    private class Sink : SegmentSink {
        val segments = mutableListOf<Recorded>()

        override fun start(startMicros: Long) {
            segments += Recorded(startMicros)
        }

        override fun write(
            bytes: ByteArray,
            offset: Int,
            length: Int,
        ) {
            val last = segments.last()
            last.bytes += bytes.copyOfRange(offset, offset + length)
        }

        override fun end(durationMillis: Long) {
            segments.last().durationMillis = durationMillis
        }

        val durations get() = segments.mapNotNull { it.durationMillis }
        val starts get() = segments.map { it.startMicros }
    }

    /** A stream of 25 frames a second, with a keyframe every [keyEvery] frames. */
    private fun stream(
        frames: Int,
        keyEvery: Int,
        startPts: Long = 90_000,
        video: Boolean = true,
        ptsAt: (Int) -> Long = { startPts + it * 3_600L },
    ): ByteArray {
        val packets = mutableListOf(Ts.pat(), Ts.pmt(video))
        for (frame in 0 until frames) {
            if (frame % 10 == 0) packets += listOf(Ts.pat(), Ts.pmt(video))
            packets += Ts.pes(Ts.TIMING_PID, ptsAt(frame), key = video && frame % keyEvery == 0)
            packets += Ts.payload(Ts.TIMING_PID)
        }
        return packets.reduce(ByteArray::plus)
    }

    @Test
    fun aSegmentEndsAtTheFirstKeyframeAfterItsTarget() {
        val sink = Sink()
        // A keyframe each half second, for 10 seconds.
        val bytes = stream(250, keyEvery = 12)
        val segmenter = TsSegmenter(sink, targetMillis = 2_000)
        segmenter.write(bytes, 0, bytes.size)
        assertEquals(listOf(2_400L, 2_400L, 2_400L, 2_400L), sink.durations)
        // Times count from the first frame, as a player does: each segment starts where the last ended.
        assertEquals(listOf(0L, 2_400_000L, 4_800_000L, 7_200_000L, 9_600_000L), sink.starts)
        assertEquals(9_960_000L, segmenter.newestMicros)
    }

    @Test
    fun framesOutOfOrderAsWithBFramesAreNotAJump() {
        val sink = Sink()
        // Each keyframe comes before the two frames shown ahead of it, a common order.
        val order = intArrayOf(0, 2, 1)
        val bytes = stream(150, keyEvery = 12) { frame -> 90_000L + (frame - frame % 3 + order[frame % 3]) * 3_600L }
        val segmenter = TsSegmenter(sink, targetMillis = 2_000)
        segmenter.write(bytes, 0, bytes.size)
        assertEquals(listOf(0L, 2_400_000L, 4_800_000L), sink.starts)
        assertEquals(5_960_000L, segmenter.newestMicros)
    }

    @Test
    fun everySegmentStartsWithTheTablesAndTheFrameThatStartsIt() {
        val sink = Sink()
        val bytes = stream(100, keyEvery = 25)
        TsSegmenter(sink).write(bytes, 0, bytes.size)
        for (segment in sink.segments) {
            assertEquals(Ts.pat().toList(), segment.bytes.copyOfRange(0, 188).toList())
            assertEquals(Ts.pmt(true).toList(), segment.bytes.copyOfRange(188, 376).toList())
            assertEquals(0x47, segment.bytes[376].toInt())
            assertTrue(segment.bytes[377].toInt() and 0x40 != 0, "a frame starts it")
        }
        assertEquals(0, sink.segments.sumOf { it.bytes.size } % 188)
    }

    @Test
    fun withoutKeyframesASegmentEndsAtOneAndAHalfTimesItsTarget() {
        val sink = Sink()
        // One keyframe, then ten seconds without, as some channels send.
        val bytes = stream(250, keyEvery = 1_000)
        TsSegmenter(sink, targetMillis = 2_000).write(bytes, 0, bytes.size)
        assertEquals(listOf(3_000L, 3_000L, 3_000L), sink.durations)
    }

    @Test
    fun soundAloneIsCutAtAnyFrame() {
        val sink = Sink()
        val bytes = stream(100, keyEvery = 1_000, video = false)
        TsSegmenter(sink, targetMillis = 2_000).write(bytes, 0, bytes.size)
        assertEquals(listOf(2_000L), sink.durations)
    }

    @Test
    fun aClockThatJumpsStartsASegmentAndTimeFollowsItAcrossTheJumpAndTheWrap() {
        val jump = Sink()
        val jumping = stream(100, keyEvery = 25) { if (it < 50) 90_000L + it * 3_600L else 9_000_000L + it * 3_600L }
        TsSegmenter(jump).write(jumping, 0, jumping.size)
        // It ends with the last frame before the jump, and the next starts where a player puts it: 99 s later.
        assertEquals(listOf(1_960L), jump.durations)
        assertEquals(listOf(0L, 101_000_000L), jump.starts)

        val wrap = Sink()
        val max = (1L shl 33) - 1
        val wrapping = stream(100, keyEvery = 25) { frame -> (max - 90_000L + frame * 3_600L) and max }
        TsSegmenter(wrap).write(wrapping, 0, wrapping.size)
        assertEquals(listOf(2_000L), wrap.durations)
        assertEquals(listOf(0L, 2_000_000L), wrap.starts)
    }

    @Test
    fun bytesInAnyPiecesAndNoiseBeforeTheFirstPacketGiveTheSameSegments() {
        val bytes = byteArrayOf(1, 2, 3) + stream(200, keyEvery = 25)
        val whole = Sink()
        TsSegmenter(whole).write(bytes, 0, bytes.size)
        val pieces = Sink()
        val segmenter = TsSegmenter(pieces)
        var at = 0
        var size = 1
        while (at < bytes.size) {
            val count = minOf(size, bytes.size - at)
            segmenter.write(bytes, at, count)
            at += count
            size = size * 3 % 1_000 + 7
        }
        assertEquals(whole.durations, pieces.durations)
        assertEquals(whole.segments.map { it.bytes.toList() }, pieces.segments.map { it.bytes.toList() })
    }

    @Test
    fun finishingEndsTheSegmentBeingWritten() {
        val sink = Sink()
        val bytes = stream(30, keyEvery = 25)
        val segmenter = TsSegmenter(sink)
        segmenter.write(bytes, 0, bytes.size)
        segmenter.finish()
        assertEquals(listOf(1_160L), sink.durations)
    }
}

/** Just enough MPEG-TS to test with: one program, one stream. */
internal object Ts {
    const val TIMING_PID = 0x100
    private const val PMT_PID = 0x1000

    private fun packet(
        pid: Int,
        unitStart: Boolean,
        adaptation: ByteArray? = null,
        payload: ByteArray,
    ): ByteArray {
        val out = ByteArray(188) { 0xFF.toByte() }
        out[0] = 0x47
        out[1] = ((if (unitStart) 0x40 else 0) or (pid shr 8)).toByte()
        out[2] = pid.toByte()
        out[3] = ((if (adaptation != null) 0x30 else 0x10)).toByte()
        var at = 4
        if (adaptation != null) {
            out[4] = adaptation.size.toByte()
            adaptation.copyInto(out, 5)
            at = 5 + adaptation.size
        }
        payload.copyInto(out, at, 0, minOf(payload.size, 188 - at))
        return out
    }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    fun pat(): ByteArray =
        packet(
            0,
            true,
            payload =
                bytes(
                    0,
                    0x00,
                    0xB0,
                    13,
                    0,
                    1,
                    0xC1,
                    0,
                    0,
                    0,
                    1,
                    0xE0 or (PMT_PID shr 8),
                    PMT_PID and 0xFF,
                    1,
                    2,
                    3,
                    4,
                ),
        )

    fun pmt(video: Boolean): ByteArray {
        val type = if (video) 0x1B else 0x0F
        return packet(
            PMT_PID,
            true,
            payload =
                bytes(
                    0,
                    0x02,
                    0xB0,
                    18,
                    0,
                    1,
                    0xC1,
                    0,
                    0,
                    0xE0 or (TIMING_PID shr 8),
                    TIMING_PID and 0xFF,
                    0xF0,
                    0,
                    type,
                    0xE0 or (TIMING_PID shr 8),
                    TIMING_PID and 0xFF,
                    0xF0,
                    0,
                    1,
                    2,
                    3,
                    4,
                ),
        )
    }

    fun pes(
        pid: Int,
        pts: Long,
        key: Boolean,
    ): ByteArray {
        val header =
            bytes(
                0,
                0,
                1,
                0xE0,
                0,
                0,
                0x80,
                0x80,
                5,
                (0x21 or ((pts shr 29).toInt() and 0x0E)),
                (pts shr 22).toInt() and 0xFF,
                ((pts shr 14).toInt() and 0xFE) or 1,
                (pts shr 7).toInt() and 0xFF,
                ((pts shl 1).toInt() and 0xFE) or 1,
            )
        return packet(pid, true, if (key) bytes(0x40) else null, header)
    }

    fun payload(pid: Int): ByteArray = packet(pid, false, payload = ByteArray(184) { 7 })
}
