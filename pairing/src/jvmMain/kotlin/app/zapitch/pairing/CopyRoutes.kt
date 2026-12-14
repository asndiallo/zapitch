package app.zapitch.pairing

import app.zapitch.presentation.copy.CopyFailedException
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.http.HttpRequestLifecycle
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.CompletableDeferred

/**
 * [sealed] waits for the person, then gives what's sent. Anything out of turn is a conflict. When it can't be given,
 * [sent] fails at once, as the exchange has had its one device.
 */
internal fun Application.copyRoutes(
    exchange: CodeExchange,
    onCode: (String) -> Unit,
    sealed: suspend () -> ByteArray,
    sent: CompletableDeferred<Unit>,
) {
    // A device that leaves while the person is still comparing the numbers isn't taken for having got the copy.
    install(HttpRequestLifecycle) { cancelCallOnClose = true }
    routing {
        codeRoutes("/copy", exchange, onCode)
        // Only the device found could read the answer, but anyone else asking would end the copy before it has it.
        get("/copy/text") {
            if (!isFrom(exchange)) {
                call.respond(HttpStatusCode.Forbidden)
            } else {
                try {
                    call.respondBytes(sealed(), ContentType.Application.OctetStream)
                    sent.complete(Unit)
                } catch (e: Exception) {
                    // Whatever went wrong, Ktor answers the other device, and this one is told.
                    sent.completeExceptionally(CopyFailedException())
                    throw e
                }
            }
        }
    }
}
