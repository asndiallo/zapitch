package app.zapitch.domain.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.concurrent.Volatile

/**
 * One provider connection of [stream], opened through [gate] so that it's the only stream connected. Refused just after
 * the last stream let go, it asks again a few times: the provider may still be counting that one.
 *
 * It may be opened again after it's closed, as players reuse their sources: [reset] first.
 */
public class GatedConnection(
    private val gate: ConnectionGate,
    private val stream: Any,
) {
    /** Whether it counts in [gate]. Taken back exactly once, whichever thread closes it. */
    private val held = MutableStateFlow(false)

    @Volatile private var closed = false

    /**
     * Waits for [gate], then [connect]s. A failure for which [refusalStatus] gives an HTTP status may be the provider
     * still counting our last stream: [discard] lets go of what the failed try left, and it's tried again after the
     * waits [ProviderLag] gives. Cancelling the caller, or [close], ends a wait.
     */
    public suspend fun <T> open(
        refusalStatus: (Exception) -> Int?,
        discard: () -> Unit,
        connect: () -> T,
    ): T {
        val sinceLetGo = gate.enter(stream)
        held.value = true
        // Closed while it entered: what close() found not yet held is let go here.
        if (closed) {
            release()
            throw CancellationException("Closed")
        }
        var waits: ArrayDeque<Long>? = null
        while (true) {
            try {
                return connect()
            } catch (refusal: Exception) {
                val status = refusalStatus(refusal) ?: throw refusal
                val left = waits ?: ArrayDeque(ProviderLag.waitsAfter(PlaybackFailure.of(status), sinceLetGo))
                waits = left
                val wait = left.removeFirstOrNull() ?: throw refusal
                discard()
                delay(wait)
                if (closed) throw CancellationException("Closed")
            }
        }
    }

    /**
     * Forgets a [close], to [open] it again. Called where the caller's own opening begins, never in [open]: a close
     * from another thread just before it would be forgotten, and the stream would connect after it was closed.
     */
    public fun reset() {
        closed = false
    }

    /** From any thread: it no longer counts in the gate. */
    public fun close() {
        closed = true
        release()
    }

    private fun release() {
        if (held.compareAndSet(expect = true, update = false)) gate.leave(stream)
    }
}
