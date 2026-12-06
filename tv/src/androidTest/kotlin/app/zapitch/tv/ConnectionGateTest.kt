package app.zapitch.tv

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.datasource.TransferListener
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.zapitch.tv.player.ConnectionGate
import app.zapitch.tv.player.GatedDataSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Most providers allow one connection per account: what the player and the live recorder open goes through one gate. */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class ConnectionGateTest {
    private val gate = ConnectionGate(patienceMillis = 5_000)
    private val spec = DataSpec(Uri.EMPTY)

    /** A provider's answer to one connection: refused [refusals] times, then open until closed. */
    private class Provider(
        private var refusals: Int = 0,
    ) : DataSource {
        val tries = AtomicInteger()

        @Volatile var open = false

        override fun addTransferListener(transferListener: TransferListener) = Unit

        override fun open(dataSpec: DataSpec): Long {
            tries.incrementAndGet()
            if (refusals-- > 0) {
                throw InvalidResponseCodeException(403, "Forbidden", null, emptyMap(), dataSpec, ByteArray(0))
            }
            open = true
            return C.LENGTH_UNSET.toLong()
        }

        override fun read(
            buffer: ByteArray,
            offset: Int,
            length: Int,
        ): Int {
            // As DefaultHttpDataSource, whose stream is gone once it's closed.
            if (!open) throw NullPointerException("No stream")
            return C.RESULT_END_OF_INPUT
        }

        override fun getUri(): Uri? = null

        override fun close() {
            open = false
        }
    }

    /** One stream, as the player or a recorder holds one: all its connections are one viewer's. */
    private inner class Stream {
        private val token = Any()

        fun source(provider: Provider = Provider()) = provider to GatedDataSource(provider, gate, token)
    }

    /** Opens [source] on a thread of its own, as the player's loader does. */
    private fun opening(source: DataSource): Pair<Thread, AtomicReference<Throwable?>> {
        val failure = AtomicReference<Throwable?>()
        val thread = Thread { runCatching { source.open(spec) }.onFailure(failure::set) }
        thread.start()
        return thread to failure
    }

    private fun until(check: () -> Boolean) {
        val until = System.currentTimeMillis() + 5_000
        while (!check() && System.currentTimeMillis() < until) Thread.sleep(10)
        assertTrue(check())
    }

    @Test
    fun aStreamConnectsOnlyOnceTheOneBeforeHasLetGo() {
        val (_, first) = Stream().source()
        first.open(spec)
        val (provider, next) = Stream().source()
        val (thread, _) = opening(next)
        Thread.sleep(300)
        assertEquals("waits while the last stream's connection is open", 0, provider.tries.get())
        first.close()
        thread.join(5_000)
        assertTrue(provider.open)
        next.close()
    }

    @Test
    fun oneStreamMayHoldSeveralConnections() {
        // An HLS playlist and its segments, or audio and video loaded apart.
        val stream = Stream()
        val (_, playlist) = stream.source()
        val (segments, segment) = stream.source()
        playlist.open(spec)
        segment.open(spec)
        assertTrue(segments.open)
        segment.close()
        playlist.close()
    }

    @Test
    fun aWaitEndsWithoutConnectingWhenTheSourceIsClosed() {
        val (_, first) = Stream().source()
        first.open(spec)
        val (provider, next) = Stream().source()
        val (thread, failure) = opening(next)
        Thread.sleep(200)
        // A recorder closed while it waits for the last connection, as when channels change quickly.
        next.close()
        thread.join(5_000)
        assertFalse(thread.isAlive)
        assertTrue(failure.get() is IOException)
        assertEquals(0, provider.tries.get())
        first.close()
    }

    @Test
    fun aWaitEndsWithoutConnectingWhenTheLoadIsCancelled() {
        val (_, first) = Stream().source()
        first.open(spec)
        val (provider, next) = Stream().source()
        val (thread, failure) = opening(next)
        Thread.sleep(200)
        // The player cancels a load by interrupting its thread.
        thread.interrupt()
        thread.join(5_000)
        assertTrue(failure.get() is InterruptedIOException)
        assertEquals(0, provider.tries.get())
        next.close()
        first.close()
    }

    @Test
    fun aConnectionThatNeverClosesIsWaitedForOnlySoLong() {
        val gate = ConnectionGate(patienceMillis = 300)
        GatedDataSource(Provider(), gate, Any()).open(spec)
        val provider = Provider()
        val started = System.currentTimeMillis()
        GatedDataSource(provider, gate, Any()).open(spec)
        assertTrue(provider.open)
        assertTrue(System.currentTimeMillis() - started in 300L..3_000L)
    }

    @Test
    fun aReadAfterACloseFromAnotherThreadEndsAsClosed() {
        // The recorder closes its connection from the main thread, which can land between two of its reads.
        val (_, source) = Stream().source()
        source.open(spec)
        val closing = Thread { source.close() }
        closing.start()
        closing.join()
        val failure = runCatching { source.read(ByteArray(1), 0, 1) }.exceptionOrNull()
        assertTrue("$failure", failure is IOException)
    }

    @Test
    fun aRefusalRightAfterTheLastStreamLetGoIsTheProviderCatchingUp() {
        val (_, first) = Stream().source()
        first.open(spec)
        first.close()
        val (provider, next) = Stream().source(Provider(refusals = 2))
        next.open(spec)
        assertTrue(provider.open)
        assertEquals(3, provider.tries.get())
        next.close()
    }

    @Test
    fun aRefusalWithNoStreamBeforeIsBelievedAtOnce() {
        val (provider, only) = Stream().source(Provider(refusals = 1))
        val refused = runCatching { only.open(spec) }.exceptionOrNull()
        assertTrue(refused is InvalidResponseCodeException)
        assertEquals(1, provider.tries.get())
        only.close()
    }

    @Test
    fun aClosedSourceStopsWaitingToAskAgain() {
        val (_, first) = Stream().source()
        first.open(spec)
        first.close()
        val (provider, next) = Stream().source(Provider(refusals = 10))
        val (thread, failure) = opening(next)
        until { provider.tries.get() >= 1 }
        next.close()
        thread.join(5_000)
        assertFalse(thread.isAlive)
        assertTrue(failure.get() is IOException)
        assertTrue(provider.tries.get() < 4)
    }
}
