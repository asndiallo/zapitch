package app.zapitch.domain.timeshift

/** What every platform's live recorder keeps, and when it keeps nothing and plays the stream directly instead. */
public object RecordingRules {
    /** At most this much live TV is kept. */
    public const val MAX_MILLIS: Long = 30 * 60 * 1_000L

    /** Segments of about two seconds, which is how finely a pause can be rewound. */
    public const val TARGET_MILLIS: Long = 2_000L

    private const val PACKET = 188
    private const val SYNC: Byte = 0x47

    /** How much of the stream to read before telling whether it can be kept. */
    public const val SNIFF_BYTES: Int = PACKET * 2

    /** Less than about a minute of HD isn't worth pausing with. */
    public const val MIN_BYTES: Long = 64L * 1024 * 1024

    private const val MIN_FREE_BYTES = 512L * 1024 * 1024

    /**
     * Whether the stream's first [length] bytes, in [head], are MPEG-TS: what the segmenter cuts. Two packets that each
     * start with a sync byte tell it from a page or a playlist.
     */
    public fun isMpegTs(
        head: ByteArray,
        length: Int,
    ): Boolean = length >= SNIFF_BYTES && head[0] == SYNC && head[PACKET] == SYNC

    /**
     * Space a recorder may use on a disk with [availableBytes] free of [totalBytes]: what it keeps already, [keptBytes],
     * plus what's free, less what the device needs to keep working.
     */
    public fun usableBytes(
        availableBytes: Long,
        totalBytes: Long,
        keptBytes: Long,
    ): Long = availableBytes - maxOf(MIN_FREE_BYTES, totalBytes / 10) + keptBytes
}
