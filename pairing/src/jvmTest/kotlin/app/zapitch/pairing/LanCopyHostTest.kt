package app.zapitch.pairing

import app.zapitch.presentation.copy.CopyFailedException
import app.zapitch.presentation.copy.CopyHost
import app.zapitch.presentation.copy.CopyStep
import app.zapitch.presentation.copy.CopyUnavailableException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import javax.crypto.Mac
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a stranger on the network can't have. That a Mac understands the answers is tried by [SwiftGuestTest]. */
class LanCopyHostTest {
    private val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
    private var advertised: String? = null
    private val host: CopyHost =
        LanCopyHost(
            Dispatchers.IO,
            advertiser = { address, _ ->
                advertised = address
                AutoCloseable { advertised = null }
            },
        ) { loopback }

    private class Session(
        val address: String,
        val code: CompletableDeferred<String>,
        val confirmed: CompletableDeferred<Unit>,
        val sending: Deferred<Unit>,
        var gathered: Boolean = false,
    )

    private fun served(
        gather: () -> String = { "secret" },
        block: suspend (Session) -> Unit,
    ) = runBlocking {
        supervisorScope {
            val address = CompletableDeferred<String>()
            val code = CompletableDeferred<String>()
            val confirmed = CompletableDeferred<Unit>()
            lateinit var session: Session
            val job =
                async {
                    host.send(
                        text = {
                            session.gathered = true
                            gather()
                        },
                        onStep = {
                            when (it) {
                                is CopyStep.Ready -> address.complete(it.address)
                                is CopyStep.Found -> code.complete(it.code)
                            }
                        },
                        confirmed = confirmed::await,
                    )
                }
            session = Session(address.await(), code, confirmed, job)
            block(session)
            job.cancelAndJoin()
        }
    }

    /** Gives what the device found shows when it asks. */
    private suspend fun proof(session: Session): String {
        val guest = TestGuest(session.address)
        guest.agree(guest.post("copy/hello", guest.commitment()).body().decodeToString())
        assertEquals(204, guest.post("copy/reveal", guest.revealed()).statusCode())
        return TestGuest.base64(guest.derived("zapitch-copy-1 proof"))
    }

    private fun text(
        session: Session,
        proof: String?,
    ) = TestGuest(session.address)
        .send("copy/text", body = null, *listOfNotNull(proof?.let { "Zapitch-Proof" to it }).toTypedArray())

    @Test
    fun nothingIsGatheredOrSentBeforeThePersonAgrees() =
        served { session ->
            val proof = proof(session)
            assertTrue(session.code.await().matches(Regex("\\d{6}")))
            val answer = text(session, proof)
            delay(300)
            assertFalse(answer.isDone)
            assertFalse(session.gathered)
            session.confirmed.complete(Unit)
            val sealed = withContext(Dispatchers.IO) { answer.get().body() }
            assertFalse("secret" in sealed.decodeToString())
            assertEquals(12 + "secret".length + 16, sealed.size)
        }

    @Test
    fun anotherDeviceAskingDoesNotEndTheCopy() =
        served { session ->
            suspend fun status(proof: String?) = withContext(Dispatchers.IO) { text(session, proof).get().statusCode() }
            assertEquals(403, status(null), "before a device is found")
            val proof = proof(session)
            session.confirmed.complete(Unit)
            listOf(null, "", "!", TestGuest.base64(ByteArray(32))).forEach { assertEquals(403, status(it), "$it") }
            assertFalse(session.gathered)
            // Longer than the server stays up once something was sent.
            delay(700)
            assertEquals(200, status(proof))
        }

    @Test
    fun aCopyThatCannotBeGatheredFailsOnBothSides() =
        served(gather = { error("damaged") }) { session ->
            val answer = text(session, proof(session))
            session.confirmed.complete(Unit)
            assertFailsWith<CopyFailedException> { withTimeout(5_000) { session.sending.await() } }
            assertEquals(500, withContext(Dispatchers.IO) { answer.get().statusCode() })
        }

    @Test
    fun aDeviceThatLeavesBeforeItIsSentFailsTheCopy() =
        served { session ->
            val (host, port) = session.address.split(":")
            val proof = proof(session)
            withContext(Dispatchers.IO) {
                Socket(host, port.toInt()).use {
                    it.getOutputStream().write(
                        "GET /copy/text HTTP/1.1\r\nHost: $host\r\nZapitch-Proof: $proof\r\n\r\n".encodeToByteArray(),
                    )
                    it.getOutputStream().flush()
                    delay(300)
                }
            }
            assertFailsWith<CopyFailedException> { withTimeout(5_000) { session.sending.await() } }
            assertFalse(session.gathered)
        }

    @Test
    fun aKeyThatWasNotCommittedToIsRefusedAndTheCommitmentSpent() =
        served { session ->
            val guest = TestGuest(session.address)
            guest.post("copy/hello", guest.commitment())
            val other = TestGuest(session.address)
            assertEquals(409, guest.post("copy/reveal", other.revealed()).statusCode())
            assertEquals(409, guest.post("copy/reveal", guest.revealed()).statusCode())
            assertFalse(session.code.isCompleted)
        }

    @Test
    fun onceADeviceIsFoundNoOtherIs() =
        served { session ->
            proof(session)
            val other = TestGuest(session.address)
            assertEquals(409, other.post("copy/hello", other.commitment()).statusCode())
        }

    @Test
    fun damagedAndHugeMessagesAreRefused() =
        served { session ->
            listOf("", "{", """{"commitment":"!"}""", """{"commitment":"AA=="}""", "x".repeat(5_000)).forEach {
                assertEquals(409, TestGuest(session.address).post("copy/hello", it).statusCode(), it.take(30))
            }
        }

    @Test
    fun aPointOffTheCurveIsRefused() {
        val exchange = CodeExchange("test")
        val nonce = ByteArray(32)
        val key = TestGuest("").key.also { it[40] = (it[40] + 1).toByte() }
        assertNotNull(exchange.hello(TestGuest.sha(key + nonce)))
        assertNull(exchange.reveal(CodeExchange.Hello(key, nonce)))
    }

    @Test
    fun itIsFoundOnlyWhileItListens() {
        served { assertEquals(it.address, advertised) }
        assertNull(advertised)
    }

    @Test
    fun withoutANetworkItSaysSo() {
        val offline = LanCopyHost(Dispatchers.IO, { _, _ -> AutoCloseable {} }) { null }
        assertFailsWith<CopyUnavailableException> { runBlocking { offline.send({ "" }, {}, {}) } }
    }
}
