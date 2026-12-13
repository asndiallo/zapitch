package app.zapitch.pairing

import app.zapitch.presentation.copy.CopyHost
import app.zapitch.presentation.copy.CopyStep
import app.zapitch.presentation.copy.CopyUnavailableException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a stranger on the network can't have. That a Mac understands the answers is tried between the two apps. */
class LanCopyHostTest {
    private val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
    private var advertised: String? = null
    private val host: CopyHost =
        LanCopyHost(
            Dispatchers.IO,
            advertiser = {
                advertised = it
                AutoCloseable { advertised = null }
            },
        ) { loopback }
    private val client = HttpClient.newHttpClient()

    private class Session(
        val address: String,
        val code: CompletableDeferred<String>,
        val confirmed: CompletableDeferred<Unit>,
        var gathered: Boolean = false,
    )

    private fun served(block: suspend (Session) -> Unit) =
        runBlocking {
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
                                "secret"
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
                session = Session(address.await(), code, confirmed)
                block(session)
                job.cancelAndJoin()
            }
        }

    private suspend fun post(
        session: Session,
        path: String,
        body: String,
    ): HttpResponse<String> =
        withContext(Dispatchers.IO) {
            client.send(
                HttpRequest
                    .newBuilder(URI("http://${session.address}/copy/$path"))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )
        }

    private val nonce = ByteArray(32) { 7 }

    private fun newKey(): ByteArray {
        val pair =
            KeyPairGenerator
                .getInstance("EC")
                .apply { initialize(ECGenParameterSpec("secp256r1")) }
                .generateKeyPair()
        // The last 65 bytes of the standard encoding are the point.
        return (pair.public as ECPublicKey).encoded.takeLast(65).toByteArray()
    }

    private fun base64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    private fun commitment(key: ByteArray) =
        """{"commitment":"${base64(MessageDigest.getInstance("SHA-256").digest(key + nonce))}"}"""

    private fun revealed(key: ByteArray) = """{"key":"${base64(key)}","nonce":"${base64(nonce)}"}"""

    @Test
    fun nothingIsGatheredOrSentBeforeThePersonAgrees() =
        served { session ->
            val key = newKey()
            assertEquals(200, post(session, "hello", commitment(key)).statusCode())
            assertEquals(204, post(session, "reveal", revealed(key)).statusCode())
            assertTrue(session.code.await().matches(Regex("\\d{6}")))
            val answer =
                client.sendAsync(
                    HttpRequest.newBuilder(URI("http://${session.address}/copy/text")).build(),
                    HttpResponse.BodyHandlers.ofByteArray(),
                )
            delay(300)
            assertFalse(answer.isDone)
            assertFalse(session.gathered)
            session.confirmed.complete(Unit)
            val sealed = withContext(Dispatchers.IO) { answer.get().body() }
            assertFalse("secret" in sealed.decodeToString())
            assertEquals(12 + "secret".length + 16, sealed.size)
        }

    @Test
    fun aKeyThatWasNotCommittedToIsRefusedAndTheCommitmentSpent() =
        served { session ->
            val key = newKey()
            post(session, "hello", commitment(key))
            assertEquals(409, post(session, "reveal", revealed(newKey())).statusCode())
            assertEquals(409, post(session, "reveal", revealed(key)).statusCode())
            assertFalse(session.code.isCompleted)
        }

    @Test
    fun onceADeviceIsFoundNoOtherIs() =
        served { session ->
            val key = newKey()
            post(session, "hello", commitment(key))
            post(session, "reveal", revealed(key))
            assertEquals(409, post(session, "hello", commitment(newKey())).statusCode())
        }

    @Test
    fun damagedAndHugeMessagesAreRefused() =
        served { session ->
            listOf("", "{", """{"commitment":"!"}""", """{"commitment":"AA=="}""", "x".repeat(5_000)).forEach {
                assertEquals(409, post(session, "hello", it).statusCode(), it.take(30))
            }
        }

    @Test
    fun aPointOffTheCurveIsRefused() {
        val exchange = CopyExchange()
        val key = newKey().also { it[40] = (it[40] + 1).toByte() }
        assertNotNull(exchange.hello(MessageDigest.getInstance("SHA-256").digest(key + nonce)))
        assertNull(exchange.reveal(CopyExchange.Hello(key, nonce)))
    }

    @Test
    fun itIsFoundOnlyWhileItListens() {
        served { assertEquals(it.address, advertised) }
        assertNull(advertised)
    }

    @Test
    fun withoutANetworkItSaysSo() {
        val offline = LanCopyHost(Dispatchers.IO, { AutoCloseable {} }) { null }
        assertFailsWith<CopyUnavailableException> { runBlocking { offline.send({ "" }, {}, {}) } }
    }
}
