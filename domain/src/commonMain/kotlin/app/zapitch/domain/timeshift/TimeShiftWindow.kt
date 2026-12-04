package app.zapitch.domain.timeshift

/**
 * The segments that can still be played: at most [maxMillis] of them, and no more than the space allows, the oldest
 * going first. Kept one after the other, they're one stream a player reads and seeks in: this says where in it each
 * time is, and which segment holds each byte.
 */
public class TimeShiftWindow(
    private val maxMillis: Long,
) {
    private val segments = ArrayDeque<Segment>()
    private var open: Segment? = null

    /** The complete segments' length: the open one is still growing. */
    public var durationMillis: Long = 0
        private set

    /** The complete segments' size. */
    public var bytes: Long = 0
        private set

    /** A new segment, [sequence], starts being written at byte [offset] of the stream, [startMicros] into it. */
    public fun open(
        sequence: Long,
        startMicros: Long,
        offset: Long,
    ) {
        open = Segment(sequence, startMicros, offset)
    }

    /** The open segment is complete. Returns what no longer fits in [maxBytes], oldest first. */
    public fun close(
        durationMillis: Long,
        bytes: Long,
        maxBytes: Long,
    ): List<Segment> {
        val segment = open ?: return emptyList()
        open = null
        segments.addLast(segment.copy(durationMillis = durationMillis, bytes = bytes))
        this.durationMillis += durationMillis
        this.bytes += bytes
        return trim(maxBytes)
    }

    /** Drops the oldest segments until the rest fit, but never the newest, which is what's live. */
    public fun trim(maxBytes: Long): List<Segment> {
        val gone = mutableListOf<Segment>()
        while (segments.size > 1 && (durationMillis > maxMillis || bytes > maxBytes)) {
            val oldest = segments.removeFirst()
            durationMillis -= oldest.durationMillis
            bytes -= oldest.bytes
            gone += oldest
        }
        return gone
    }

    /**
     * Where to start reading to play from [micros]: the last segment starting at or before it, or the oldest kept when
     * that's gone, or null before anything is written.
     */
    public fun seekPoint(micros: Long): Segment? {
        val writing = open
        if (writing != null && writing.startMicros <= micros) return writing
        var found = segments.firstOrNull() ?: return writing
        // Binary search: half an hour is about a thousand segments, looked up on every seek.
        var low = 0
        var high = segments.size - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (segments[middle].startMicros <= micros) {
                found = segments[middle]
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return found
    }

    /** The newest segment: going back to live plays from its start. */
    public fun newest(): Segment? = open ?: segments.lastOrNull()

    /** The oldest segment still kept. */
    public fun oldest(): Segment? = segments.firstOrNull() ?: open

    /** The segment that holds byte [offset] of the stream, if it's still kept or being written. */
    public fun segmentAt(offset: Long): Segment? {
        val writing = open
        if (writing != null && offset >= writing.offset) return writing
        var low = 0
        var high = segments.size - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val segment = segments[middle]
            when {
                offset < segment.offset -> high = middle - 1
                offset >= segment.offset + segment.bytes -> low = middle + 1
                else -> return segment
            }
        }
        return null
    }
}
