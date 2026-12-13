package app.zapitch.pairing

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.util.escapeHTML
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import java.io.IOException
import java.net.Inet4Address
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

private const val MAX_FAILURES = 10
private const val LOADING_PLACEHOLDER = "{{loading}}"

/**
 * A page for a phone on the same network, that sends one thing back. Nothing leaves the network, and the page encrypts
 * what it sends with a key that only exists in the QR code.
 */
internal class PhonePage<T>(
    /** Files of this module, the page itself first. */
    private val html: String,
    private val script: String,
    /** Shown until the page is ready. */
    private val loading: String,
    /** The page's wording, as JSON. */
    private val form: String,
    private val maxBytes: Long,
    /** As the page's script seals with. */
    private val context: String,
    private val read: (ByteArray) -> Answer<T>,
) {
    sealed interface Answer<out T> {
        class Accepted<T>(
            val value: T,
        ) : Answer<T>

        /** The page says why, and the person can try again. */
        class Refused(
            val status: HttpStatusCode,
        ) : Answer<Nothing>

        /** Not something the page sends. */
        data object Invalid : Answer<Nothing>
    }

    /** [unavailable] is thrown when no phone can reach this device. */
    suspend fun receive(
        address: Inet4Address?,
        dispatcher: CoroutineDispatcher,
        unavailable: () -> Exception,
        onReady: (address: String) -> Unit,
    ): T =
        withContext(dispatcher) {
            if (address == null) throw unavailable()
            val key = ByteArray(SealedMessage.KEY_BYTES).also(SecureRandom()::nextBytes)
            try {
                serveOnce(
                    address,
                    routes = { result -> routes(key, result, unavailable) },
                    onReady = { onReady("http://$it/#${encode(key)}") },
                )
            } catch (_: IOException) {
                throw unavailable()
            } finally {
                key.fill(0)
            }
        }

    private fun encode(key: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(key)

    private fun Application.routes(
        key: ByteArray,
        result: CompletableDeferred<T>,
        unavailable: () -> Exception,
    ) {
        val failures = AtomicInteger()
        strictHeaders()
        routing {
            get("/") {
                val page = resource(html).decodeToString().replace(LOADING_PLACEHOLDER, loading.escapeHTML())
                call.respondText(page, ContentType.Text.Html)
            }
            (shared + ("/$script" to (script to ContentType.Application.JavaScript))).forEach { (path, file) ->
                get(path) { call.respondBytes(resource(file.first), file.second) }
            }
            get("/form.json") { call.respondText(form, ContentType.Application.Json) }
            post("/submit") {
                val message = body()?.let { SealedMessage.open(key, context, it) }
                when (val answer = message?.let(read) ?: Answer.Invalid) {
                    is Answer.Accepted -> {
                        // Only the first one counts.
                        val first = result.complete(answer.value)
                        call.respond(if (first) HttpStatusCode.NoContent else HttpStatusCode.Gone)
                    }

                    is Answer.Refused -> {
                        call.respond(answer.status)
                    }

                    Answer.Invalid -> {
                        call.respond(HttpStatusCode.Forbidden)
                        // Guessing a 256-bit key is hopeless, but there's no reason to keep answering.
                        if (failures.incrementAndGet() >= MAX_FAILURES) result.completeExceptionally(unavailable())
                    }
                }
            }
        }
    }

    private suspend fun RoutingContext.body(): ByteArray? {
        val bytes = call.receiveChannel().readBuffer(maxBytes + 1).readByteArray()
        return bytes.takeIf { it.size <= maxBytes }
    }

    private companion object {
        /** What every such page uses. */
        val shared =
            mapOf(
                "/seal.js" to ("seal.js" to ContentType.Application.JavaScript),
                "/page.css" to ("page.css" to ContentType.Text.CSS),
                "/noble/aes.js" to ("noble/aes.js" to ContentType.Application.JavaScript),
                // Stored without the underscore: Android leaves files starting with one out of the app.
                "/noble/_polyval.js" to ("noble/polyval.js" to ContentType.Application.JavaScript),
                "/noble/utils.js" to ("noble/utils.js" to ContentType.Application.JavaScript),
            )
    }
}

/** For every answer: a page may only use what this device serves. */
internal fun Application.strictHeaders() {
    intercept(ApplicationCallPipeline.Plugins) {
        securityHeaders.forEach { (name, value) -> call.response.header(name, value) }
    }
}

private val securityHeaders =
    mapOf(
        "Content-Security-Policy" to
            "default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; " +
            "base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
        "X-Content-Type-Options" to "nosniff",
        "Referrer-Policy" to "no-referrer",
        "Cache-Control" to "no-store",
    )

internal fun resource(name: String): ByteArray =
    checkNotNull(PhonePage::class.java.getResourceAsStream("/app/zapitch/pairing/$name")) { name }
        .use { it.readBytes() }
