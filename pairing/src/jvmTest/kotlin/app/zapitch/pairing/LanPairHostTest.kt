package app.zapitch.pairing

import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.DeviceKey
import app.zapitch.domain.model.PairedDevice
import app.zapitch.presentation.copy.CopyFailedException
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LanPairHostTest {
    private val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
    private val devices = MemoryDevices()
    private val host =
        LanPairHost(Dispatchers.IO, { _, _ -> AutoCloseable {} }, devices, "Living room") { loopback }

    private class Session(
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
                            onStep = { if (it is CopyStep.Ready) address.complete(it.address) },
                            confirmed = confirmed::await,
                        )
                    }
                val guest = TestGuest(address.await())
                guest.agree(guest.post("pair/hello", guest.commitment()).body().decodeToString())
                assertEquals(204, guest.post("pair/reveal", guest.revealed()).statusCode())
                block(Session(guest, confirmed, pairing))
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
            assertFailsWith<CopyFailedException> { withTimeout(5_000) { session.pairing.await() } }
        }

    @Test
    fun aCopyAndAPairingShareNothing() {
        val copy = CodeExchange("zapitch-copy-1")
        val guest = TestGuest("")
        assertNull(copy.reveal(CodeExchange.Hello(guest.key, guest.nonce)), "nothing was committed to")
        copy.hello(TestGuest.sha(guest.key + guest.nonce))?.let {
            guest.agree("""{"key":"${TestGuest.base64(it.key)}","nonce":"${TestGuest.base64(it.nonce)}"}""")
        }
        copy.reveal(CodeExchange.Hello(guest.key, guest.nonce))
        assertTrue(copy.isFrom(guest.derived("zapitch-copy-1 proof")))
        assertFalse(copy.isFrom(guest.derived("zapitch-pair-1 proof")))
    }

    @Test
    fun withoutANetworkItSaysSo() {
        val offline = LanPairHost(Dispatchers.IO, { _, _ -> AutoCloseable {} }, devices, "TV") { null }
        assertFailsWith<CopyUnavailableException> { runBlocking { offline.pair({}, {}) } }
    }
}
