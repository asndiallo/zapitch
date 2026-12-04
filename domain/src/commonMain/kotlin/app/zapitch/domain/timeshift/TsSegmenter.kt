package app.zapitch.domain.timeshift

/**
 * Cuts a live MPEG-TS into short segments that a player can seek between, as it arrives.
 *
 * A segment ends at a keyframe once [targetMillis] have passed, or at any frame after one and a half times that, since
 * some channels send a keyframe only every ten seconds. Each segment starts with the stream's tables, so it can be read
 * on its own. Times come from the video, or the sound when there's no video, and count from the first frame, as a
 * player reading the stream from its start counts them: across the clock's wrap, and across jumps.
 *
 * It reads bytes in place and keeps no more than one packet, because it runs for as long as someone watches.
 */
public class TsSegmenter(
    private val sink: SegmentSink,
    private val targetMillis: Long = 2_000,
) {
    private val packet = ByteArray(PACKET)
    private var filled = 0
    private val pat = ByteArray(PACKET)
    private val pmt = ByteArray(PACKET)
    private var hasPat = false
    private var hasPmt = false
    private var pmtPid = -1
    private var timingPid = -1

    /** Video has keyframe marks. A timing stream of sound doesn't need them: every frame is a start. */
    private var timingIsVideo = false
    private var started = false
    private var lastPts = 0L

    /** Ticks of 90 kHz since the first frame, not wrapped, so they keep counting for as long as it runs. */
    private var ticks = 0L
    private var segmentStart = 0L
    private var newest = 0L

    /** Where the newest frame seen is, from the first: what's live. */
    public val newestMicros: Long get() = micros(newest)

    public fun write(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ) {
        var index = offset
        val end = offset + length
        while (index < end) {
            if (filled == 0) {
                // Lost sync, or before the first packet: skip to the next sync byte.
                while (index < end && bytes[index] != SYNC) index++
                if (index == end) return
            }
            val count = minOf(PACKET - filled, end - index)
            bytes.copyInto(packet, filled, index, index + count)
            filled += count
            index += count
            if (filled == PACKET) {
                filled = 0
                accept()
            }
        }
    }

    /** Ends the segment being written, when the stream stops. Its length is what's been seen of it. */
    public fun finish() {
        if (!started) return
        sink.end(millis(ticks - segmentStart))
        started = false
    }

    private fun accept() {
        val pid = ((packet[1].toInt() and 0x1F) shl 8) or packet[2].u
        val unitStart = packet[1].toInt() and 0x40 != 0
        val control = (packet[3].toInt() shr 4) and 0x3
        var payload = 4
        var randomAccess = false
        if (control and 0x2 != 0) {
            val adaptation = packet[4].u
            randomAccess = adaptation > 0 && packet[5].toInt() and 0x40 != 0
            payload = 5 + adaptation
        }
        val hasPayload = control and 0x1 != 0 && payload < PACKET
        if (hasPayload && unitStart) {
            when (pid) {
                PAT_PID -> readPat(payload)
                pmtPid -> readPmt(payload)
                timingPid -> timingUnit(payload, randomAccess || !timingIsVideo)
            }
        }
        if (started) sink.write(packet, 0, PACKET)
    }

    private fun readPat(payload: Int) {
        val table = payload + 1 + packet[payload].u
        if (table + 8 > PACKET || packet[table].u != 0) return
        // The section ends with a 4-byte checksum.
        val end = minOf(table + 3 + sectionLength(table) - 4, PACKET)
        var entry = table + 8
        while (entry + 4 <= end) {
            val program = (packet[entry].u shl 8) or packet[entry + 1].u
            if (program != 0) {
                pmtPid = ((packet[entry + 2].toInt() and 0x1F) shl 8) or packet[entry + 3].u
                packet.copyInto(pat)
                hasPat = true
                return
            }
            entry += 4
        }
    }

    private fun readPmt(payload: Int) {
        val table = payload + 1 + packet[payload].u
        if (table + 12 > PACKET || packet[table].u != 2) return
        val end = minOf(table + 3 + sectionLength(table) - 4, PACKET)
        var entry = table + 12 + (((packet[table + 10].toInt() and 0x0F) shl 8) or packet[table + 11].u)
        var video = -1
        var audio = -1
        while (entry + 5 <= end) {
            val type = packet[entry].u
            val pid = ((packet[entry + 1].toInt() and 0x1F) shl 8) or packet[entry + 2].u
            if (video < 0 && type in VIDEO_TYPES) video = pid
            if (audio < 0 && type in AUDIO_TYPES) audio = pid
            entry += 5 + (((packet[entry + 3].toInt() and 0x0F) shl 8) or packet[entry + 4].u)
        }
        val timing = if (video >= 0) video else audio
        if (timing < 0) return
        timingIsVideo = video >= 0
        timingPid = timing
        packet.copyInto(pmt)
        hasPmt = true
    }

    /** A new frame of the stream that times segments starts in this packet. */
    private fun timingUnit(
        payload: Int,
        canStart: Boolean,
    ) {
        val pts = pts(payload) ?: return
        if (!started) {
            if (!hasPat || !hasPmt) return
            lastPts = pts
            begin()
            return
        }
        // The shorter way round the 33-bit clock, as a player takes it.
        val wrapped = (pts - lastPts) and MASK
        val step = if (wrapped < HALF) wrapped else wrapped - (MASK + 1)
        val before = ticks
        lastPts = pts
        ticks += step
        newest = maxOf(newest, ticks)
        if (step >= JUMP_TICKS || step < -BACK_TICKS) {
            // The provider restarted its clock: a segment starts there, so seeking lands either side of the jump.
            sink.end(millis(before - segmentStart))
            begin()
            return
        }
        val elapsed = millis(ticks - segmentStart)
        if (elapsed >= targetMillis && (canStart || elapsed * 2 >= targetMillis * 3)) {
            sink.end(elapsed)
            begin()
        }
    }

    private fun begin() {
        sink.start(micros(ticks))
        sink.write(pat, 0, PACKET)
        sink.write(pmt, 0, PACKET)
        segmentStart = ticks
        started = true
    }

    private fun pts(payload: Int): Long? {
        if (payload + 14 > PACKET) return null
        val prefix = packet[payload].u == 0 && packet[payload + 1].u == 0 && packet[payload + 2].u == 1
        if (!prefix || packet[payload + 7].toInt() and 0x80 == 0) return null
        val at = payload + 9
        return ((packet[at].toLong() shr 1) and 0x7) shl 30 or
            (packet[at + 1].u.toLong() shl 22) or
            ((packet[at + 2].u.toLong() shr 1) shl 15) or
            (packet[at + 3].u.toLong() shl 7) or
            (packet[at + 4].u.toLong() shr 1)
    }

    private fun sectionLength(table: Int) = ((packet[table + 1].toInt() and 0x0F) shl 8) or packet[table + 2].u

    private val Byte.u get() = toInt() and 0xFF

    private companion object {
        const val PACKET = 188
        const val SYNC: Byte = 0x47
        const val PAT_PID = 0

        /** Timestamps count 90,000 a second in 33 bits, and wrap around. */
        const val MASK = (1L shl 33) - 1
        const val HALF = 1L shl 32
        const val JUMP_TICKS = 10L * 90_000
        const val BACK_TICKS = 90_000L

        /** MPEG-1 and 2, MPEG-4, H.264, H.265, and the HEVC that some providers mark as private. */
        val VIDEO_TYPES = setOf(0x01, 0x02, 0x10, 0x1B, 0x24, 0xEA)

        /** MPEG audio, AAC, AC-3 and E-AC-3. */
        val AUDIO_TYPES = setOf(0x03, 0x04, 0x0F, 0x11, 0x81, 0x87)

        fun millis(ticks: Long) = ticks / 90

        fun micros(ticks: Long) = ticks * 100 / 9
    }
}
