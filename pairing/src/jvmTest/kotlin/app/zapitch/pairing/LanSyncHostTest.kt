package app.zapitch.pairing

import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.DeviceKey
import app.zapitch.domain.model.PairedDevice
import app.zapitch.presentation.sync.SyncReply
import app.zapitch.presentation.sync.SyncTalk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ExecutionException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class LanSyncHostTest {
    private val key = ByteArray(32) { it.toByte() }
    private val mac = PairedDevice(DeviceId("mac"), "Office", DeviceKey(TestGuest.base64(key)))
    private val devices = MemoryDevices(mac)
    private val network = MutableStateFlow<Inet4Address?>(InetAddress.getByName("127.0.0.1") as Inet4Address)
    private val advertised = MutableStateFlow<String?>(null)
    private val heard = mutableListOf<String>()
    private val talk =
        object : SyncTalk {
            override fun changes() = emptyFlow<Long>()

            override suspend fun start() = ""

            override suspend fun reply(said: String): SyncReply? {
                heard += said
                return if (said == "newer") null else SyncReply("re: $said", done = true)
            }
        }
    private val host =
        LanSyncHost(
            Dispatchers.IO,
            { address, device ->
                assertEquals(DeviceId("tv"), device)
                advertised.value = address
                AutoCloseable { advertised.value = null }
            },
            devices,
            talk,
            network,
        )

    private fun serving(block: suspend () -> Unit) =
        runBlocking {
            val serving = launch { host.serve() }
            withTimeout(20_000) { block() }
            serving.cancelAndJoin()
            assertNull(advertised.value)
        }

    private suspend fun address() = advertised.filterNotNull().first()

    private fun TestGuest.opening(
        id: String = "mac",
        paired: ByteArray = key(),
    ): String {
        val proof = TestGuest.derived(paired, TestGuest.sha(this.key + nonce), "zapitch-sync-1 proof")
        return """{"device":"$id","proof":"${TestGuest.base64(proof)}",${revealed().drop(1)}"""
    }

    private fun key() = key

    private suspend fun opened(): TestGuest {
        val guest = TestGuest(address())
        val answer = guest.post("sync/open", guest.opening())
        assertEquals(200, answer.statusCode())
        guest.agree(answer.body().decodeToString())
        return guest
    }

    private fun TestGuest.sealed(
        text: String,
        number: Int = 0,
        paired: ByteArray = key(),
    ) = SealedMessage.seal(
        derived("zapitch-sync-1 guest", paired),
        "zapitch-sync-1 $number",
        text.encodeToByteArray(),
    )

    private suspend fun TestGuest.say(
        sealed: ByteArray,
        id: String = "mac",
    ) = post("sync/say", sealed, "Zapitch-Device" to id)

    private fun TestGuest.read(
        sealed: ByteArray,
        number: Int = 0,
    ) = SealedMessage
        .open(derived("zapitch-sync-1 host", key()), "zapitch-sync-1 $number", sealed)
        ?.decodeToString()

    @Test
    fun aPairedDeviceIsAnsweredAndNothingShowsOnTheWay() =
        serving {
            val guest = opened()
            val first = guest.say(guest.sealed("login"))
            assertEquals("re: login", guest.read(first.body()))
            assertFalse("login" in first.body().decodeToString())
            assertEquals("re: more", guest.read(guest.say(guest.sealed("more", 1)).body(), 1))
        }

    @Test
    fun whoeverIsNotPairedIsNotHeard() =
        serving {
            val stranger = TestGuest(address())
            listOf(
                stranger.opening(paired = ByteArray(32)),
                stranger.opening(id = "other"),
                TestGuest(address()).opening().replace("\"nonce\":\"B", "\"nonce\":\"C"),
                "{",
                "x".repeat(5_000),
            ).forEach { assertEquals(403, stranger.post("sync/open", it).statusCode(), it.take(40)) }
            assertEquals(403, stranger.say(ByteArray(100)).statusCode(), "without a session")
            assertEquals(emptyList(), heard)
        }

    @Test
    fun aMessageIsHeardOnceAndInItsOwnSession() =
        serving {
            val guest = opened()
            val recorded = guest.sealed("first")
            assertEquals(200, guest.say(recorded).statusCode())
            assertEquals(403, guest.say(recorded).statusCode(), "again")
            assertEquals(403, guest.say(guest.sealed("third", 2)).statusCode(), "one was left out")
            assertEquals(403, guest.say(guest.sealed("x", 1, paired = ByteArray(32))).statusCode(), "another key")
            assertEquals(200, guest.say(guest.sealed("second", 1)).statusCode(), "none of it ended the session")
            val next = opened()
            assertEquals(403, next.say(recorded).statusCode(), "in another session")
            assertEquals(listOf("first", "second"), heard)
        }

    @Test
    fun eachSessionHasKeysOfItsOwn() =
        serving {
            val keys = List(2) { opened().derived("zapitch-sync-1 guest", key) }
            assertFalse(keys[0].contentEquals(keys[1]))
            assertContentEquals(key, key())
        }

    @Test
    fun aVersionThatIsNotUnderstoodIsToldApart() =
        serving {
            val guest = opened()
            assertEquals(422, guest.say(guest.sealed("newer")).statusCode())
        }

    @Test
    fun aDeviceThatIsNoLongerPairedIsCutOffAtOnce() =
        serving {
            devices.save(PairedDevice(DeviceId("tablet"), "Tablet", DeviceKey(TestGuest.base64(ByteArray(32)))))
            val guest = opened()
            devices.remove(mac.id)
            assertEquals(403, guest.say(guest.sealed("x")).statusCode())
            assertEquals(emptyList(), heard)
        }

    @Test
    fun nothingListensWithoutAPairedDeviceOrANetwork() =
        serving {
            val before = address()
            devices.remove(mac.id)
            advertised.first { it == null }
            val refused = assertFailsWith<ExecutionException> { TestGuest(before).send("sync/open", null).get() }
            assertIs<ConnectException>(refused.cause)
            devices.save(mac)
            address()
            network.value = null
            advertised.first { it == null }
            network.value = InetAddress.getByName("127.0.0.1") as Inet4Address
            assertNotEquals("", address())
            delay(1)
            opened()
        }
}
