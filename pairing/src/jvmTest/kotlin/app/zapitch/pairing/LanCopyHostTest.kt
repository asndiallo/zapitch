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
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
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

    /** The other device's side, as `TvLink.swift` works it out. */
    private suspend fun proof(session: Session): String {
        val pair =
            KeyPairGenerator
                .getInstance("EC")
                .apply { initialize(ECGenParameterSpec("secp256r1")) }
                .generateKeyPair()
        val key = (pair.public as ECPublicKey).encoded.takeLast(65).toByteArray()
        val (theirKey, theirNonce) =
            Regex("\"(?:key|nonce)\":\"([^\"]+)\"")
                .findAll(post(session, "hello", commitment(key)).body())
                .map { Base64.getDecoder().decode(it.groupValues[1]) }
                .toList()
        assertEquals(204, post(session, "reveal", revealed(key)).statusCode())
        // What comes before the point in the standard encoding is the same for every key of this curve.
        val encoded = (pair.public as ECPublicKey).encoded.dropLast(65).toByteArray() + theirKey
        val shared =
            KeyAgreement.getInstance("ECDH").run {
                init(pair.private)
                doPhase(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(encoded)), true)
                generateSecret()
            }
        val transcript = MessageDigest.getInstance("SHA-256").digest(key + theirKey + nonce + theirNonce)
        return base64(hmac(hmac(transcript, shared), "zapitch-copy-1 proof".encodeToByteArray() + 1))
    }

    private fun hmac(
        key: ByteArray,
        data: ByteArray,
    ): ByteArray = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)

    private fun text(
        session: Session,
        proof: String?,
    ) = client.sendAsync(
        HttpRequest
            .newBuilder(URI("http://${session.address}/copy/text"))
            .apply { if (proof != null) header("Zapitch-Proof", proof) }
            .build(),
        HttpResponse.BodyHandlers.ofByteArray(),
    )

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
            listOf(null, "", "!", base64(ByteArray(32))).forEach { assertEquals(403, status(it), "$it") }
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
