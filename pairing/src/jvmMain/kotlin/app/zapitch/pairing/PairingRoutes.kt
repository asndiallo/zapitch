package app.zapitch.pairing

import app.zapitch.presentation.pairing.PairingUnavailableException
import app.zapitch.presentation.pairing.SignInSubmission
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
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicInteger

private const val MAX_SUBMISSION_BYTES = 16_384L
private const val MAX_FAILURES = 10
private const val LOADING_PLACEHOLDER = "{{loading}}"

private val files =
    mapOf(
        "/page.js" to ("page.js" to ContentType.Application.JavaScript),
        "/page.css" to ("page.css" to ContentType.Text.CSS),
        "/noble/aes.js" to ("noble/aes.js" to ContentType.Application.JavaScript),
        // Stored without the underscore: Android leaves files starting with one out of the app.
        "/noble/_polyval.js" to ("noble/polyval.js" to ContentType.Application.JavaScript),
        "/noble/utils.js" to ("noble/utils.js" to ContentType.Application.JavaScript),
    )

internal fun Application.pairingRoutes(
    page: PairingPage,
    key: ByteArray,
    result: CompletableDeferred<SignInSubmission>,
) {
    val failures = AtomicInteger()
    intercept(ApplicationCallPipeline.Plugins) {
        securityHeaders.forEach { (name, value) -> call.response.header(name, value) }
    }
    routing {
        get("/") {
            val html = resource("index.html").decodeToString().replace(LOADING_PLACEHOLDER, page.loading.escapeHTML())
            call.respondText(html, ContentType.Text.Html)
        }
        files.forEach { (path, file) ->
            get(path) { call.respondBytes(resource(file.first), file.second) }
        }
        get("/form.json") {
            call.respondText(Json.encodeToString(page.form()), ContentType.Application.Json)
        }
        post("/submit") {
            val submission = readSealed()?.let { SealedSubmission.open(key, it) }
            when {
                submission == null -> {
                    call.respond(HttpStatusCode.Forbidden)
                    // Guessing a 256-bit key is hopeless, but there's no reason to keep answering.
                    if (failures.incrementAndGet() >= MAX_FAILURES) {
                        result.completeExceptionally(PairingUnavailableException())
                    }
                }

                // Only the first one counts.
                result.complete(submission) -> {
                    call.respond(HttpStatusCode.NoContent)
                }

                else -> {
                    call.respond(HttpStatusCode.Gone)
                }
            }
        }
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

private suspend fun RoutingContext.readSealed(): ByteArray? {
    val bytes = call.receiveChannel().readBuffer(MAX_SUBMISSION_BYTES + 1).readByteArray()
    return bytes.takeIf { it.size <= MAX_SUBMISSION_BYTES }
}

private fun resource(name: String): ByteArray =
    checkNotNull(PairingPage::class.java.getResourceAsStream("/app/zapitch/pairing/$name")) { name }
        .use { it.readBytes() }
