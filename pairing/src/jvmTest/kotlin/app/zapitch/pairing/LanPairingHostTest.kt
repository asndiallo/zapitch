package app.zapitch.pairing

import app.zapitch.presentation.pairing.PairingUnavailableException
import app.zapitch.presentation.pairing.SignInSubmission
import app.zapitch.presentation.signin.SignInField
import app.zapitch.presentation.signin.SignInMethod
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import java.io.File
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LanPairingHostTest {
    private val page =
        PairingPage("Title", "<Loading>", "Send", "Sent", "Failed", methodLabel = { it.name }, fieldLabel = { it.name })
    private val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
    private val host = LanPairingHost(page, Dispatchers.IO) { loopback }
    private val client = HttpClient.newHttpClient()
    private val json = """{"method":"M3u","values":{"PlaylistUrl":" http://l "}}"""
    private val expected = SignInSubmission(SignInMethod.M3u, mapOf(SignInField.PlaylistUrl to "http://l"))

    private class Session(
        val base: String,
        val key: ByteArray,
        val result: Deferred<SignInSubmission>,
    )

    private fun paired(block: suspend (Session) -> Unit) =
        runBlocking {
            supervisorScope {
                val address = CompletableDeferred<String>()
                val result = async { host.receive { address.complete(it) } }
                val (base, key) = address.await().split("#")
                block(Session(base, Base64.getUrlDecoder().decode(key), result))
                result.cancelAndJoin()
            }
        }

    private suspend fun get(url: String): HttpResponse<String> =
        withContext(Dispatchers.IO) {
            client.send(HttpRequest.newBuilder(URI(url)).build(), HttpResponse.BodyHandlers.ofString())
        }

    private suspend fun post(
        url: String,
        body: ByteArray,
    ): Int =
        withContext(Dispatchers.IO) {
            val request = HttpRequest.newBuilder(URI(url)).POST(HttpRequest.BodyPublishers.ofByteArray(body)).build()
            client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
        }

    private fun seal(
        key: ByteArray,
        text: String,
        context: String = "zapitch-pairing-1",
    ): ByteArray {
        val nonce = ByteArray(12) { it.toByte() }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(context.toByteArray())
        return nonce + cipher.doFinal(text.toByteArray())
    }

    @Test
    fun opensWhatTheBrowserLibraryProduces() {
        // Made with the bundled noble-ciphers, key 0..31 and nonce 100..111.
        val sealed =
            Base64.getDecoder().decode(
                "ZGVmZ2hpamtsbW5vMzmzAw2BOfocWH2l6RBI0WC0Z2b+CYBQnaqOGJfC3CT9mjSVPn65Pt+bDEuNeOXgby22glgrLFiWlIMVRq/I" +
                    "uX2upnPm65NmQY1U+A+WgeXFzQQm",
            )
        assertEquals(
            SignInSubmission(SignInMethod.M3u, mapOf(SignInField.PlaylistUrl to "http://tv.example/é.m3u")),
            SealedSubmission.open(ByteArray(32) { it.toByte() }, sealed),
        )
    }

    @Test
    fun acceptsOneSubmissionThenStopsListening() =
        paired { session ->
            assertEquals(204, post(session.base + "submit", seal(session.key, json)))
            assertEquals(expected, session.result.await())
            assertFailsWith<ConnectException> { get(session.base) }
        }

    @Test
    fun aSecondSubmissionIsRefused() =
        paired { session ->
            post(session.base + "submit", seal(session.key, json))
            assertEquals(410, post(session.base + "submit", seal(session.key, json)))
            assertEquals(expected, session.result.await())
        }

    @Test
    fun refusesAnythingNotSealedWithTheCode() =
        paired { session ->
            val tooLong = "a".repeat(3_000)
            val bad =
                listOf(
                    ByteArray(0),
                    json.toByteArray(),
                    seal(ByteArray(32), json),
                    seal(session.key, json, context = "other"),
                    seal(session.key, "not json"),
                    seal(session.key, """{"method":"Nope","values":{}}"""),
                    seal(session.key, """{"method":"M3u","values":{"PlaylistUrl":" "}}"""),
                    seal(session.key, """{"method":"M3u","values":{"PlaylistUrl":"$tooLong"}}"""),
                )
            bad.forEachIndexed { index, body -> assertEquals(403, post(session.base + "submit", body), "case $index") }
            assertFalse(session.result.isCompleted)
            assertEquals(204, post(session.base + "submit", seal(session.key, json)))
        }

    @Test
    fun refusesOversizedBodies() =
        paired { session ->
            assertEquals(403, post(session.base + "submit", seal(session.key, "x".repeat(17_000))))
        }

    @Test
    fun givesUpAfterManyBadAttempts() =
        paired { session ->
            repeat(10) { post(session.base + "submit", ByteArray(40)) }
            assertFailsWith<PairingUnavailableException> { session.result.await() }
        }

    @Test
    fun cancellingStopsListening() =
        paired { session ->
            assertEquals(200, get(session.base).statusCode())
            session.result.cancelAndJoin()
            assertFailsWith<ConnectException> { get(session.base) }
        }

    @Test
    fun servesOnlyItsOwnFilesWithStrictHeaders() =
        paired { session ->
            listOf(
                "",
                "page.js",
                "seal.js",
                "page.css",
                "form.json",
                "noble/aes.js",
                "noble/_polyval.js",
                "noble/utils.js",
            ).forEach { path ->
                val response = get(session.base + path)
                assertEquals(200, response.statusCode(), path)
                val policy = response.headers().firstValue("Content-Security-Policy").orElse("")
                assertTrue("default-src 'none'" in policy, path)
                assertEquals("no-store", response.headers().firstValue("Cache-Control").orElse(""))
            }
            listOf("noble/LICENSE", "noble/../index.html", "..%2f..%2fetc/passwd", "submit").forEach {
                assertNotEquals(200, get(session.base + it).statusCode(), it)
            }
        }

    @Test
    fun theFormListsEveryMethodAndNeverTheKey() =
        paired { session ->
            val form = get(session.base + "form.json").body()
            (SignInMethod.entries.map { it.name } + SignInField.entries.map { it.name }).forEach {
                assertTrue(it in form, it)
            }
            assertFalse(Base64.getUrlEncoder().withoutPadding().encodeToString(session.key) in form)
        }

    @Test
    fun explainsItselfUntilTheFormIsReady() =
        paired { session ->
            val html = get(session.base).body()
            assertTrue("&lt;Loading&gt;" in html)
            assertFalse("{{" in html)
        }

    @Test
    fun noFileNameIsLostInAndroidPackaging() {
        val folder = File("src/jvmMain/resources/app/zapitch/pairing")
        val ignored =
            folder
                .walk()
                .filter { it.name.startsWith("_") || it.name.startsWith(".") }
                .toList()
        assertEquals(emptyList(), ignored)
    }

    @Test
    fun everyCodeIsDifferent() {
        val keys = mutableListOf<String>()
        repeat(2) { paired { session -> keys += session.key.joinToString() } }
        assertNotEquals(keys[0], keys[1])
    }

    @Test
    fun reportsMissingNetwork() {
        assertFailsWith<PairingUnavailableException> {
            runBlocking { LanPairingHost(page, Dispatchers.IO) { null }.receive {} }
        }
        assertNull(SealedSubmission.open(ByteArray(32), ByteArray(5)))
    }
}
