package app.zapitch.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import app.zapitch.domain.playback.ConnectionGate
import app.zapitch.domain.playback.GatedConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.io.InterruptedIOException

/**
 * A provider connection of [stream] that opens through [gate], as [GatedConnection] says. The player opens it on a
 * loading thread of its own and closes it from any thread, so the wait blocks that thread and a close ends it.
 */
@OptIn(UnstableApi::class)
internal class GatedDataSource(
    private val upstream: DataSource,
    gate: ConnectionGate,
    stream: Any,
) : DataSource by upstream {
    private val connection = GatedConnection(gate, stream)

    @Volatile private var closed = false

    @Volatile private var opening: Job? = null

    override fun open(dataSpec: DataSpec): Long {
        closed = false
        connection.reset()
        try {
            return runBlocking {
                opening = coroutineContext.job
                // A close() that came before there was a wait to cancel.
                if (closed) throw IOException("Closed")
                connection.open(
                    refusalStatus = { (it as? HttpDataSource.InvalidResponseCodeException)?.responseCode },
                    discard = upstream::close,
                ) { upstream.open(dataSpec) }
            }
        } catch (interrupted: InterruptedException) {
            throw interrupted(interrupted)
        } catch (cancelled: CancellationException) {
            if (Thread.currentThread().isInterrupted) throw interrupted(cancelled)
            throw IOException("Closed", cancelled)
        } finally {
            opening = null
        }
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int =
        try {
            upstream.read(buffer, offset, length)
        } catch (racing: RuntimeException) {
            // A provider connection isn't made to be closed from another thread: once it has been, a read fails in
            // its own way. That's the end of the stream as its reader expects it, not a crash.
            if (closed) throw IOException("Closed", racing) else throw racing
        }

    /** From any thread: ends a wait to connect, and a read in progress or the next one. */
    override fun close() {
        closed = true
        opening?.cancel()
        try {
            upstream.close()
        } finally {
            connection.close()
        }
    }

    /** The player cancels a load by interrupting it, and expects to be told so. */
    private fun interrupted(cause: Throwable): InterruptedIOException {
        Thread.currentThread().interrupt()
        return InterruptedIOException().apply { initCause(cause) }
    }

    /** Makes the connections of one stream. */
    class Factory(
        private val upstream: DataSource.Factory,
        private val gate: ConnectionGate,
    ) : DataSource.Factory {
        private val stream = Any()

        override fun createDataSource(): DataSource = GatedDataSource(upstream.createDataSource(), gate, stream)
    }
}
