package app.zapitch.domain.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * Lets one stream at a time hold provider connections: most providers allow one per account, and refuse the next while
 * another is open. A stream is what one viewer holds, through as many connections as it needs, such as an HLS playlist
 * and its segments, or a live recording.
 *
 * A stream's connections wait until every other stream's have closed. A player closes its own on its loading thread a
 * moment after it's stopped, so without the wait the next channel, or a recorder taking over, connects first.
 *
 * Every platform's player opens through one gate, so the rule is the same whatever plays the stream.
 */
public class ConnectionGate(
    private val patienceMillis: Long,
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
    /** Replaced, never changed, so that a wait can tell that something happened. */
    private class Holders(
        val open: Map<Any, Int> = emptyMap(),
        val lastToLetGo: Any? = null,
        val letGoAt: ComparableTimeMark? = null,
    ) {
        fun freeFor(stream: Any) = open.keys.all { it === stream }

        fun entered(stream: Any) = Holders(open + (stream to (open[stream] ?: 0) + 1), lastToLetGo, letGoAt)

        fun left(
            stream: Any,
            now: ComparableTimeMark,
        ): Holders {
            val count = open[stream] ?: return this
            return if (count > 1) {
                Holders(open + (stream to count - 1), lastToLetGo, letGoAt)
            } else {
                Holders(open - stream, stream, now)
            }
        }

        fun sinceOtherLetGo(stream: Any): Long? =
            letGoAt?.takeIf { lastToLetGo != null && lastToLetGo !== stream }?.elapsedNow()?.inWholeMilliseconds
    }

    private val holders = MutableStateFlow(Holders())

    /**
     * Waits until [stream] is the only one with connections, and counts one more for it. A connection still open after
     * [patienceMillis] is stuck, so waiting longer helps nobody and the wait ends anyway. Cancelling the caller ends the
     * wait without counting anything.
     *
     * @return how long ago the last other stream let go of its connections, or null if none has.
     */
    public suspend fun enter(stream: Any): Long? {
        val deadline = timeSource.markNow() + patienceMillis.milliseconds
        while (true) {
            val now = holders.value
            if (now.freeFor(stream) || deadline.hasPassedNow()) {
                // Holders compare by identity, so this fails only if another stream changed them meanwhile.
                if (holders.compareAndSet(now, now.entered(stream))) return now.sinceOtherLetGo(stream)
            } else {
                withTimeoutOrNull(-deadline.elapsedNow()) { holders.first { it !== now } }
            }
        }
    }

    /** One of [stream]'s connections has closed. From any thread. */
    public fun leave(stream: Any) {
        val now = timeSource.markNow()
        holders.update { it.left(stream, now) }
    }
}
