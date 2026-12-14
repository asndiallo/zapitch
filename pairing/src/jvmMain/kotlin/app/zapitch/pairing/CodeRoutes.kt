package app.zapitch.pairing

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.post
import io.ktor.utils.io.readBuffer
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

private const val MAX_HELLO_BYTES = 1_024L

/** As in the Mac's TvLink.swift. */
private const val PROOF_HEADER = "Zapitch-Proof"

/** Finds one device through [exchange]. Anything out of turn is a conflict. */
internal fun Route.codeRoutes(
    path: String,
    exchange: CodeExchange,
    onCode: (String) -> Unit,
) {
    post("$path/hello") {
        val mine = read { dto: CommitmentDto -> Base64.decode(dto.commitment) }?.let(exchange::hello)
        if (mine == null) {
            call.respond(HttpStatusCode.Conflict)
        } else {
            respondJson(KeyDto(Base64.encode(mine.key), Base64.encode(mine.nonce)))
        }
    }
    post("$path/reveal") {
        val theirs = read { dto: KeyDto -> CodeExchange.Hello(Base64.decode(dto.key), Base64.decode(dto.nonce)) }
        val code = theirs?.let(exchange::reveal)
        if (code == null) {
            call.respond(HttpStatusCode.Conflict)
        } else {
            onCode(code)
            call.respond(HttpStatusCode.NoContent)
        }
    }
}

/** Whether it's the device found that asks. */
internal fun RoutingContext.isFrom(exchange: CodeExchange): Boolean =
    call.request.headers[PROOF_HEADER]
        ?.let(::decoded)
        ?.let(exchange::isFrom) ?: false

private fun decoded(text: String): ByteArray? =
    try {
        Base64.decode(text)
    } catch (_: IllegalArgumentException) {
        null
    }

/** Null when it's longer than [max]. */
internal suspend fun RoutingContext.readBytes(max: Long): ByteArray? =
    call
        .receiveChannel()
        .readBuffer(max + 1)
        .readByteArray()
        .takeIf { it.size <= max }

/** Null when it's too long or damaged. */
internal suspend inline fun <reified T, R> RoutingContext.read(decode: (T) -> R): R? {
    val bytes = readBytes(MAX_HELLO_BYTES) ?: return null
    return try {
        decode(Json.decodeFromString<T>(bytes.decodeToString()))
    } catch (_: IllegalArgumentException) {
        null
    }
}

internal suspend inline fun <reified T> RoutingContext.respondJson(answer: T) =
    call.respondText(Json.encodeToString(answer), ContentType.Application.Json)

@Serializable
private class CommitmentDto(
    val commitment: String,
)

/** A P-256 key as in X9.63, and 32 random bytes, both as base64. */
@Serializable
internal class KeyDto(
    val key: String,
    val nonce: String,
)
