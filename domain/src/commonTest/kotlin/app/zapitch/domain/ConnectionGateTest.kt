@file:OptIn(ExperimentalCoroutinesApi::class)

package app.zapitch.domain

import app.zapitch.domain.playback.ConnectionGate
import app.zapitch.domain.playback.GatedConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Most providers allow one connection per account: what the player and the live recorder open goes through one gate. */
class ConnectionGateTest {
    private class Refused(
        val status: Int,
    ) : Exception("Refused")

    /** A provider's answer to one connection: refused [refusals] times, then open until closed. */
    private class Provider(
        private var refusals: Int = 0,
    ) {
        var tries = 0
        var open = false

        fun connect() {
            tries++
            if (refusals-- > 0) throw Refused(403)
            open = true
        }
    }

    private fun TestScope.gate(patienceMillis: Long = 5_000) = ConnectionGate(patienceMillis, testScheduler.timeSource)

    /** One stream, as the player or a recorder holds one: all its connections are one viewer's. */
    private class Stream(
        private val gate: ConnectionGate,
    ) {
        private val token = Any()

        fun connection() = GatedConnection(gate, token)
    }

    private suspend fun GatedConnection.open(provider: Provider) =
        open(refusalStatus = { (it as? Refused)?.status }, discard = {}, connect = provider::connect)

    @Test
    fun aStreamConnectsOnlyOnceTheOneBeforeHasLetGo() =
        runTest {
            val gate = gate()
            val first = Stream(gate).connection()
            first.open(Provider())
            val provider = Provider()
            val next = Stream(gate).connection()
            val opening = async { next.open(provider) }
            testScheduler.advanceTimeBy(300)
            assertEquals(0, provider.tries, "waits while the last stream's connection is open")
            first.close()
            opening.await()
            assertTrue(provider.open)
        }

    @Test
    fun oneStreamMayHoldSeveralConnections() =
        runTest {
            // An HLS playlist and its segments, or audio and video loaded apart.
            val stream = Stream(gate())
            val segments = Provider()
            stream.connection().open(Provider())
            stream.connection().open(segments)
            assertTrue(segments.open)
        }

    @Test
    fun aStreamWaitsForEveryConnectionOfTheOneBefore() =
        runTest {
            val gate = gate()
            val before = Stream(gate)
            val playlist = before.connection().also { it.open(Provider()) }
            val segment = before.connection().also { it.open(Provider()) }
            val provider = Provider()
            val opening = async { Stream(gate).connection().open(provider) }
            playlist.close()
            runCurrent()
            assertEquals(0, provider.tries)
            segment.close()
            opening.await()
            assertTrue(provider.open)
        }

    @Test
    fun closingTwiceLetsGoOnce() =
        runTest {
            val gate = gate()
            val before = Stream(gate)
            val playlist = before.connection().also { it.open(Provider()) }
            before.connection().open(Provider())
            playlist.close()
            playlist.close()
            val provider = Provider()
            val opening = async { Stream(gate).connection().open(provider) }
            testScheduler.advanceTimeBy(1_000)
            assertEquals(0, provider.tries, "the other connection of the stream before is still open")
            opening.cancel()
        }

    @Test
    fun aWaitEndsWithoutConnectingWhenCancelled() =
        runTest {
            val gate = gate()
            val first = Stream(gate).connection().also { it.open(Provider()) }
            val provider = Provider()
            val opening = async { Stream(gate).connection().open(provider) }
            testScheduler.advanceTimeBy(200)
            // A recorder closed while it waits for the last connection, as when channels change quickly.
            opening.cancel()
            assertFailsWith<CancellationException> { opening.await() }
            assertEquals(0, provider.tries)
            first.close()
            val after = Provider()
            Stream(gate).connection().open(after)
            assertTrue(after.open, "a cancelled wait holds nothing")
        }

    @Test
    fun aConnectionClosedAsItEntersLetsGoAtOnce() =
        runTest {
            val gate = gate()
            val first = Stream(gate).connection().also { it.open(Provider()) }
            val provider = Provider()
            val late = Stream(gate).connection()
            val opening = async { late.open(provider) }
            runCurrent()
            // Closed from another thread before the wait could be cancelled.
            late.close()
            first.close()
            assertFailsWith<CancellationException> { opening.await() }
            assertEquals(0, provider.tries)
            val after = Provider()
            Stream(gate).connection().open(after)
            assertTrue(after.open)
            assertEquals(0L, testScheduler.currentTime, "nothing was left holding the gate")
        }

    @Test
    fun aConnectionThatNeverClosesIsWaitedForOnlySoLong() =
        runTest {
            val gate = gate(patienceMillis = 300)
            Stream(gate).connection().open(Provider())
            val provider = Provider()
            Stream(gate).connection().open(provider)
            assertTrue(provider.open)
            assertEquals(300L, testScheduler.currentTime)
        }

    @Test
    fun aRefusalRightAfterTheLastStreamLetGoIsTheProviderCatchingUp() =
        runTest {
            val gate = gate()
            Stream(gate).connection().apply {
                open(Provider())
                close()
            }
            val provider = Provider(refusals = 2)
            var discarded = 0
            Stream(gate).connection().open({ (it as? Refused)?.status }, { discarded++ }, provider::connect)
            assertTrue(provider.open)
            assertEquals(3, provider.tries)
            assertEquals(2, discarded, "what each refused try left is let go")
            assertEquals(1_000L, testScheduler.currentTime, "asked again after 300 and 700 ms")
        }

    @Test
    fun aRefusalLongAfterTheLastStreamLetGoIsBelieved() =
        runTest {
            val gate = gate()
            Stream(gate).connection().apply {
                open(Provider())
                close()
            }
            testScheduler.advanceTimeBy(10_000)
            val provider = Provider(refusals = 1)
            assertFailsWith<Refused> { Stream(gate).connection().open(provider) }
            assertEquals(1, provider.tries)
        }

    @Test
    fun aRefusalWithNoStreamBeforeIsBelievedAtOnce() =
        runTest {
            val provider = Provider(refusals = 1)
            assertFailsWith<Refused> { Stream(gate()).connection().open(provider) }
            assertEquals(1, provider.tries)
        }

    @Test
    fun anErrorThatIsNotARefusalIsNotRetried() =
        runTest {
            val gate = gate()
            Stream(gate).connection().apply {
                open(Provider())
                close()
            }
            var tries = 0
            assertFailsWith<IllegalStateException> {
                Stream(gate).connection().open({ (it as? Refused)?.status }, {}) {
                    tries++
                    error("No route")
                }
            }
            assertEquals(1, tries)
        }

    @Test
    fun aClosedConnectionStopsAskingAgain() =
        runTest {
            val gate = gate()
            Stream(gate).connection().apply {
                open(Provider())
                close()
            }
            val provider = Provider(refusals = 10)
            val next = Stream(gate).connection()
            val opening = async { next.open(provider) }
            runCurrent()
            assertEquals(1, provider.tries)
            next.close()
            assertFailsWith<CancellationException> { opening.await() }
            assertTrue(provider.tries < 4)
        }

    @Test
    fun aConnectionCanBeOpenedAgainAfterItIsClosed() =
        runTest {
            // Players reuse their sources: open, close, open.
            val gate = gate()
            val connection = Stream(gate).connection()
            connection.open(Provider())
            connection.close()
            connection.reset()
            val again = Provider()
            connection.open(again)
            assertTrue(again.open)
            assertFalse(testScheduler.currentTime > 0)
        }

    @Test
    fun aCloseBeforeTheOpenItRacedIsNotLost() =
        runTest {
            // The player's opening thread is past its own check when another thread closes it: the gate is free, so
            // nothing would suspend to notice.
            val gate = gate()
            val connection = Stream(gate).connection()
            connection.reset()
            connection.close()
            val provider = Provider()
            assertFailsWith<CancellationException> { connection.open(provider) }
            assertEquals(0, provider.tries, "connected after it was closed")
            val next = Provider()
            Stream(gate).connection().open(next)
            assertTrue(next.open, "the closed connection still counts in the gate")
            assertEquals(0L, testScheduler.currentTime)
        }
}
