package app.zapitch.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.ProviderLag
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A provider connection of [stream] that opens through [gate], so that it's the only stream connected. Refused just
 * after the last stream let go, it asks again a few times: the provider may still be counting that one.
 */
@OptIn(UnstableApi::class)
internal class GatedDataSource(
    private val upstream: DataSource,
    private val gate: ConnectionGate,
    private val stream: Any,
) : DataSource by upstream {
    private val held = AtomicBoolean()

    @Volatile private var closed = false

    override fun open(dataSpec: DataSpec): Long {
        closed = false
        val sinceLetGo = gate.enter(stream) { closed }
        held.set(true)
        var waits: ArrayDeque<Long>? = null
        while (true) {
            try {
                return upstream.open(dataSpec)
            } catch (refusal: HttpDataSource.InvalidResponseCodeException) {
                val left =
                    waits ?: ArrayDeque(ProviderLag.waitsAfter(PlaybackFailure.of(refusal.responseCode), sinceLetGo))
                waits = left
                val wait = left.removeFirstOrNull() ?: throw refusal
                upstream.close()
                gate.rest(wait) { closed }
            }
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
        gate.wake()
        try {
            upstream.close()
        } finally {
            if (held.getAndSet(false)) gate.leave(stream)
        }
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
