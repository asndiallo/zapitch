package app.zapitch.domain.timeshift

/**
 * One piece of a recording, from a keyframe where it can, named by its [sequence] number. It starts [startMicros] into
 * the stream and at byte [offset] of the stream kept as one, which is where a player seeking to it reads from.
 */
public data class Segment(
    val sequence: Long,
    val startMicros: Long,
    val offset: Long,
    val durationMillis: Long = 0,
    val bytes: Long = 0,
)
