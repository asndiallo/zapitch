package app.zapitch.pairing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import java.util.concurrent.CompletableFuture
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The other device's side, as the Mac works it out, written apart from the code it tests. That the Mac's own code
 * understands the answers is tried by [SwiftGuestTest].
 */
internal class TestGuest(
    private val address: String,
) {
    private val pair =
        KeyPairGenerator.getInstance("EC").run {
            initialize(ECGenParameterSpec("secp256r1"))
            generateKeyPair()
        }

    // The last 65 bytes of the standard encoding are the point. What comes before is the same for every key.
    val key = (pair.public as ECPublicKey).encoded.takeLast(65).toByteArray()
    val nonce = ByteArray(32) { 7 }
    private lateinit var shared: ByteArray
    private lateinit var transcript: ByteArray

    fun commitment() = """{"commitment":"${base64(sha(key + nonce))}"}"""

    fun revealed() = """{"key":"${base64(key)}","nonce":"${base64(nonce)}"}"""

    /** Takes in the host's key and nonce. */
    fun agree(answer: String) {
        val (theirKey, theirNonce) =
            Regex("\"(?:key|nonce)\":\"([^\"]+)\"")
                .findAll(answer)
                .map { Base64.getDecoder().decode(it.groupValues[1]) }
                .toList()
        val encoded = (pair.public as ECPublicKey).encoded.dropLast(65).toByteArray() + theirKey
        shared =
            KeyAgreement.getInstance("ECDH").run {
                init(pair.private)
                doPhase(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(encoded)), true)
                generateSecret()
            }
        transcript = sha(key + theirKey + nonce + theirNonce)
    }

    /** For one [use], from what was agreed and [paired]. */
    fun derived(
        use: String,
        paired: ByteArray = ByteArray(0),
    ): ByteArray = derived(shared + paired, transcript, use)

    suspend fun post(
        path: String,
        body: ByteArray,
        vararg headers: Pair<String, String>,
    ): HttpResponse<ByteArray> = withContext(Dispatchers.IO) { send(path, body, *headers).get() }

    suspend fun post(
        path: String,
        body: String,
    ): HttpResponse<ByteArray> = post(path, body.encodeToByteArray())

    fun send(
        path: String,
        body: ByteArray?,
        vararg headers: Pair<String, String>,
    ): CompletableFuture<HttpResponse<ByteArray>> {
        val request = HttpRequest.newBuilder(URI("http://$address/$path"))
        headers.forEach { (name, value) -> request.header(name, value) }
        if (body != null) request.POST(HttpRequest.BodyPublishers.ofByteArray(body))
        return client.sendAsync(request.build(), HttpResponse.BodyHandlers.ofByteArray())
    }

    companion object {
        private val client = HttpClient.newHttpClient()

        fun base64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

        fun sha(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

        fun derived(
            secret: ByteArray,
            salt: ByteArray,
            use: String,
        ): ByteArray = hmac(hmac(salt, secret), use.encodeToByteArray() + 1)

        private fun hmac(
            key: ByteArray,
            data: ByteArray,
        ): ByteArray = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)
    }
}
