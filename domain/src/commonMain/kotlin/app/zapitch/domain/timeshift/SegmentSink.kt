package app.zapitch.domain.timeshift

/** Where [TsSegmenter] puts what it cuts: one segment at a time, in parts, from its start to its end. */
public interface SegmentSink {
    /**
     * A new segment starts, at [startMicros] from the start of the stream, as a player reading the whole stream
     * times it.
     */
    public fun start(startMicros: Long)

    public fun write(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    )

    /** The segment that started last is complete, [durationMillis] long. */
    public fun end(durationMillis: Long)
}
