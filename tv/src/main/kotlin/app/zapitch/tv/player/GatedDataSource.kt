package app.zapitch.tv.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import app.zapitch.domain.playback.PlaybackFailure
import app.zapitch.domain.playback.ProviderLag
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

    /** Also ends a wait to connect, from any thread. */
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
