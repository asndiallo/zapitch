package app.zapitch.pairing

import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.DeviceKey
import app.zapitch.domain.model.PairedDevice
import app.zapitch.presentation.sync.PairFailedException
import app.zapitch.presentation.sync.PairStep
import app.zapitch.presentation.sync.PairUnavailableException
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LanPairHostTest {
    private val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
    private val devices = MemoryDevices()
    private var advertised: String? = null
    private val host =
        LanPairHost(
            Dispatchers.IO,
            advertiser = { address, _ ->
                advertised = address
                AutoCloseable { advertised = null }
            },
            devices,
            "Living room",
        ) { loopback }

    private class Session(
        val address: String,
        val guest: TestGuest,
        val confirmed: CompletableDeferred<Unit>,
        val pairing: Deferred<PairedDevice>,
    )

    /** With a device found. */
    private fun found(block: suspend (Session) -> Unit) =
        runBlocking {
            supervisorScope {
                val address = CompletableDeferred<String>()
                val confirmed = CompletableDeferred<Unit>()
                val pairing =
                    async {
                        host.pair(
                            onStep = { if (it is PairStep.Ready) address.complete(it.address) },
                            confirmed = confirmed::await,
                        )
                    }
                val guest = TestGuest(address.await())
                guest.agree(guest.post("pair/hello", guest.commitment()).body().decodeToString())
                assertEquals(204, guest.post("pair/reveal", guest.revealed()).statusCode())
                block(Session(address.await(), guest, confirmed, pairing))
                pairing.cancelAndJoin()
            }
        }

    private fun TestGuest.introduce(
        who: String = """{"id":"mac","name":"Office"}""",
        key: ByteArray = derived("zapitch-pair-1 key"),
        proof: ByteArray = derived("zapitch-pair-1 proof"),
    ) = send(
        "pair/device",
        SealedMessage.seal(key, "zapitch-pair-1 guest", who.encodeToByteArray()),
        "Zapitch-Proof" to TestGuest.base64(proof),
    )

    private suspend fun <T> java.util.concurrent.Future<T>.result(): T = withContext(Dispatchers.IO) { get() }

    @Test
    fun oncePairedBothHaveTheSameKeyAndKnowEachOther() =
        found { session ->
            val answer = session.guest.introduce()
            delay(300)
            assertFalse(answer.isDone)
            assertTrue(devices.known.value.isEmpty(), "not before the person agrees")
            session.confirmed.complete(Unit)
            val key = session.guest.derived("zapitch-pair-1 device")
            val mac = PairedDevice(DeviceId("mac"), "Office", DeviceKey(TestGuest.base64(key)))
            val sealed = answer.result().body()
            assertEquals(
                """{"id":"tv","name":"Living room"}""",
                SealedMessage
                    .open(session.guest.derived("zapitch-pair-1 key"), "zapitch-pair-1 host", sealed)
                    ?.decodeToString(),
            )
            assertFalse("Living" in sealed.decodeToString())
            assertEquals(mac, withTimeout(5_000) { session.pairing.await() })
            assertEquals(listOf(mac), devices.known.value)
        }

    @Test
    fun aStrangerIsNeitherPairedNorEndsIt() =
        found { session ->
            session.confirmed.complete(Unit)
            listOf(
                session.guest.introduce(proof = ByteArray(32)),
                session.guest.introduce(key = ByteArray(32)),
                session.guest.introduce(who = "{"),
                session.guest.introduce(who = "x".repeat(5_000)),
            ).forEach { assertEquals(403, it.result().statusCode()) }
            assertTrue(devices.known.value.isEmpty())
            assertEquals(
                200,
                session.guest
                    .introduce()
                    .result()
                    .statusCode(),
            )
        }

    @Test
    fun aDeviceThatCannotBeKeptFailsOnBothSides() =
        found { session ->
            devices.refuses = true
            session.confirmed.complete(Unit)
            assertEquals(
                500,
                session.guest
                    .introduce()
                    .result()
                    .statusCode(),
            )
            assertFailsWith<PairFailedException> { withTimeout(5_000) { session.pairing.await() } }
        }

    /** Digits and keys are tied to one use, so nothing from another can pass for them. */
    @Test
    fun twoUsesShareNothing() {
        val exchange = CodeExchange("one")
        val guest = TestGuest("")
        assertNull(exchange.reveal(CodeExchange.Hello(guest.key, guest.nonce)), "nothing was committed to")
        exchange.hello(TestGuest.sha(guest.key + guest.nonce))?.let {
            guest.agree("""{"key":"${TestGuest.base64(it.key)}","nonce":"${TestGuest.base64(it.nonce)}"}""")
        }
        exchange.reveal(CodeExchange.Hello(guest.key, guest.nonce))
        assertTrue(exchange.isFrom(guest.derived("one proof")))
        assertFalse(exchange.isFrom(guest.derived("two proof")))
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
    fun aDeviceThatLeavesBeforeThePersonAgreesIsNotKept() =
        found { session ->
            val (host, port) = session.address.split(":")
            val proof = TestGuest.base64(session.guest.derived("zapitch-pair-1 proof"))
            val key = session.guest.derived("zapitch-pair-1 key")
            val who = SealedMessage.seal(key, "zapitch-pair-1 guest", """{"id":"mac","name":"A"}""".encodeToByteArray())
            val head =
                "POST /pair/device HTTP/1.1\r\nHost: $host\r\nZapitch-Proof: $proof\r\n" +
                    "Content-Length: ${who.size}\r\n\r\n"
            withContext(Dispatchers.IO) {
                Socket(host, port.toInt()).use {
                    it.getOutputStream().write(head.encodeToByteArray() + who)
                    it.getOutputStream().flush()
                    delay(300)
                }
            }
            assertFailsWith<PairFailedException> { withTimeout(5_000) { session.pairing.await() } }
            assertTrue(devices.known.value.isEmpty())
        }

    /** With nobody found yet. */
    private fun waiting(block: suspend (address: String, code: CompletableDeferred<String>) -> Unit) =
        runBlocking {
            supervisorScope {
                val address = CompletableDeferred<String>()
                val code = CompletableDeferred<String>()
                val onStep = { step: PairStep ->
                    when (step) {
                        is PairStep.Ready -> address.complete(step.address)
                        is PairStep.Found -> code.complete(step.code)
                    }
                    Unit
                }
                val pairing = async { host.pair(onStep) {} }
                block(address.await(), code)
                pairing.cancelAndJoin()
            }
        }

    @Test
    fun aKeyThatWasNotCommittedToIsRefusedAndTheCommitmentSpent() =
        waiting { address, code ->
            val guest = TestGuest(address)
            guest.post("pair/hello", guest.commitment())
            assertEquals(409, guest.post("pair/reveal", TestGuest(address).revealed()).statusCode())
            assertEquals(409, guest.post("pair/reveal", guest.revealed()).statusCode())
            assertFalse(code.isCompleted)
        }

    @Test
    fun onceADeviceIsFoundNoOtherIs() =
        waiting { address, code ->
            val guest = TestGuest(address)
            guest.post("pair/hello", guest.commitment())
            assertEquals(204, guest.post("pair/reveal", guest.revealed()).statusCode())
            assertTrue(code.await().matches(Regex("\\d{6}")))
            val other = TestGuest(address)
            assertEquals(409, other.post("pair/hello", other.commitment()).statusCode())
        }

    @Test
    fun damagedAndHugeMessagesAreRefused() =
        waiting { address, _ ->
            listOf("", "{", """{"commitment":"!"}""", """{"commitment":"AA=="}""", "x".repeat(5_000)).forEach {
                assertEquals(409, TestGuest(address).post("pair/hello", it).statusCode(), it.take(30))
            }
        }

    @Test
    fun itIsFoundOnlyWhileItListens() {
        waiting { address, _ -> assertEquals(address, advertised) }
        assertNull(advertised)
    }

    @Test
    fun withoutANetworkItSaysSo() {
        val offline = LanPairHost(Dispatchers.IO, { _, _ -> AutoCloseable {} }, devices, "TV") { null }
        assertFailsWith<PairUnavailableException> { runBlocking { offline.pair({}, {}) } }
    }
}
