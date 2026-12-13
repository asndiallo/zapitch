package app.zapitch.pairing

import app.zapitch.domain.model.PairedDevice
import app.zapitch.presentation.sync.SyncTalk
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.encoding.Base64

/** Everything of many profiles that have been watched for years is a few megabytes. */
private const val MAX_SAID_BYTES = 32L shl 20

/** As in the Mac's SyncLink.swift. */
private const val DEVICE_HEADER = "Zapitch-Device"

/** One session for each device: opening another ends the one before, as after a Mac that went to sleep. */
private class Talking(
    val session: SyncSession,
) {
    val turn = Mutex()
}

/**
 * [paired] gives a device by its id, if it's still one. Whoever isn't is forbidden, with nothing said about why, and
 * what it sends isn't read.
 */
internal fun Application.syncRoutes(
    paired: suspend (id: String) -> PairedDevice?,
    talk: SyncTalk,
) {
    val sessions = ConcurrentHashMap<String, Talking>()
    routing {
        post("/sync/open") {
            val session =
                read { dto: OpenDto -> dto }?.let { dto ->
                    val device = paired(dto.device) ?: return@let null
                    started(device, dto)?.also { sessions[dto.device] = Talking(it) }
                }
            if (session == null) {
                call.respond(HttpStatusCode.Forbidden)
            } else {
                respondJson(KeyDto(Base64.encode(session.key), Base64.encode(session.nonce)))
            }
        }
        post("/sync/say") {
            val id = call.request.headers[DEVICE_HEADER]
            val talking = id?.let(sessions::get)
            if (talking == null || paired(id) == null) {
                call.respond(HttpStatusCode.Forbidden)
                return@post
            }
            talking.turn.withLock {
                val said = readBytes(MAX_SAID_BYTES)?.let(talking.session::open)
                val reply = said?.let { talk.reply(it.decodeToString()) }
                when {
                    said == null -> {
                        call.respond(HttpStatusCode.Forbidden)
                    }

                    // The two have versions that don't understand each other.
                    reply == null -> {
                        call.respond(HttpStatusCode.UnprocessableEntity)
                    }

                    else -> {
                        val sealed = talking.session.seal(reply.text.encodeToByteArray())
                        call.respondBytes(sealed, ContentType.Application.OctetStream)
                    }
                }
            }
        }
    }
}

private fun started(
    device: PairedDevice,
    dto: OpenDto,
): SyncSession? =
    try {
        SyncSession.start(device.key, Base64.decode(dto.key), Base64.decode(dto.nonce), Base64.decode(dto.proof))
    } catch (_: IllegalArgumentException) {
        null
    }

@Serializable
private class OpenDto(
    val device: String,
    val key: String,
    val nonce: String,
    val proof: String,
)
