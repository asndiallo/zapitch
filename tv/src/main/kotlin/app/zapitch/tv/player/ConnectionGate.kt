package app.zapitch.tv.player

import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Lets one stream at a time hold provider connections: most providers allow one per account, and refuse the next while
 * another is open. A stream is what one viewer holds, through as many connections as it needs, such as an HLS playlist
 * and its segments, or a live recording.
 *
 * A stream's connections wait until every other stream's have closed. A player closes its own on its loading thread a
 * moment after it's stopped, so without the wait the next channel, or a recorder taking over, connects first.
 */
internal class ConnectionGate(
    private val patienceMillis: Long,
) {
    private val lock = ReentrantLock()
    private val changed = lock.newCondition()
    private val open = HashMap<Any, Int>()
    private var lastToLetGo: Any? = null
    private var letGoAtNanos = 0L

    /**
     * Waits until [stream] is the only one with connections, and counts one more for it. A connection still open after
     * [patienceMillis] is stuck, so waiting longer helps nobody and the wait ends anyway. Ends with an error when
     * [cancelled] or interrupted.
     *
     * @return how long ago the last other stream let go of its connections, or null if none has.
     */
    fun enter(
        stream: Any,
        cancelled: () -> Boolean,
    ): Long? =
        lock.withLock {
            var left = TimeUnit.MILLISECONDS.toNanos(patienceMillis)
            while (open.keys.any { it !== stream } && left > 0) left = await(left, cancelled)
            if (cancelled()) throw IOException("Closed")
            open[stream] = (open[stream] ?: 0) + 1
            lastToLetGo
                ?.takeIf { it !== stream }
                ?.let { TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - letGoAtNanos) }
        }

    /** One of [stream]'s connections has closed. */
    fun leave(stream: Any) {
        lock.withLock {
            val count = open[stream] ?: return
            if (count > 1) {
                open[stream] = count - 1
            } else {
                open.remove(stream)
                lastToLetGo = stream
                letGoAtNanos = System.nanoTime()
            }
            changed.signalAll()
        }
    }

    /** Waits [millis], unless [cancelled] or interrupted first. */
    fun rest(
        millis: Long,
        cancelled: () -> Boolean,
    ) = lock.withLock {
        var left = TimeUnit.MILLISECONDS.toNanos(millis)
        while (left > 0) left = await(left, cancelled)
        if (cancelled()) throw IOException("Closed")
    }

    /** Has every wait check again whether it's cancelled. */
    fun wake() = lock.withLock { changed.signalAll() }

    private fun await(
        nanos: Long,
        cancelled: () -> Boolean,
    ): Long {
        if (cancelled()) throw IOException("Closed")
        try {
            return changed.awaitNanos(nanos)
        } catch (interrupted: InterruptedException) {
            // The player cancels a load by interrupting it.
            Thread.currentThread().interrupt()
            throw InterruptedIOException().apply { initCause(interrupted) }
        }
    }
}
