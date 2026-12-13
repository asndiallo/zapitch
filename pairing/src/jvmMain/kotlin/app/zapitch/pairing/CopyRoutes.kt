package app.zapitch.pairing

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

private const val MAX_BODY_BYTES = 1_024L

/** As in the Mac's TvLink.swift. */
private const val PROOF_HEADER = "Zapitch-Proof"

/** [sealed] waits for the person, then gives what's sent. Anything out of turn is a conflict. */
internal fun Application.copyRoutes(
    exchange: CopyExchange,
    onCode: (String) -> Unit,
    sealed: suspend () -> ByteArray,
    sent: CompletableDeferred<Unit>,
) {
    routing {
        post("/copy/hello") {
            val mine = read { dto: CommitmentDto -> Base64.decode(dto.commitment) }?.let(exchange::hello)
            if (mine == null) {
                call.respond(HttpStatusCode.Conflict)
            } else {
                val answer = KeyDto(Base64.encode(mine.key), Base64.encode(mine.nonce))
                call.respondText(Json.encodeToString(answer), ContentType.Application.Json)
            }
        }
        post("/copy/reveal") {
            val theirs = read { dto: KeyDto -> CopyExchange.Hello(Base64.decode(dto.key), Base64.decode(dto.nonce)) }
            val code = theirs?.let(exchange::reveal)
            if (code == null) {
                call.respond(HttpStatusCode.Conflict)
            } else {
                onCode(code)
                call.respond(HttpStatusCode.NoContent)
            }
        }
        // Only the device found could read the answer, but anyone else asking would end the copy before it has it.
        get("/copy/text") {
            val proof = call.request.headers[PROOF_HEADER]?.let { decoded(it) }
            if (proof == null || !exchange.isFrom(proof)) {
                call.respond(HttpStatusCode.Forbidden)
            } else {
                call.respondBytes(sealed(), ContentType.Application.OctetStream)
                sent.complete(Unit)
            }
        }
    }
}

private fun decoded(text: String): ByteArray? =
    try {
        Base64.decode(text)
    } catch (_: IllegalArgumentException) {
        null
    }

/** Null when it's too long or damaged. */
private suspend inline fun <reified T, R> RoutingContext.read(decode: (T) -> R): R? {
    val bytes = call.receiveChannel().readBuffer(MAX_BODY_BYTES + 1).readByteArray()
    if (bytes.size > MAX_BODY_BYTES) return null
    return try {
        decode(Json.decodeFromString<T>(bytes.decodeToString()))
    } catch (_: IllegalArgumentException) {
        null
    }
}

@Serializable
private class CommitmentDto(
    val commitment: String,
)

@Serializable
private class KeyDto(
    val key: String,
    val nonce: String,
)
