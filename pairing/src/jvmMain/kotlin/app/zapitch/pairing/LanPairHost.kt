package app.zapitch.pairing

import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.DeviceKey
import app.zapitch.domain.model.PairedDevice
import app.zapitch.domain.port.PairedDevices
import app.zapitch.presentation.copy.CopyFailedException
import app.zapitch.presentation.copy.CopyStep
import app.zapitch.presentation.copy.CopyUnavailableException
import app.zapitch.presentation.sync.PairHost
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.http.HttpRequestLifecycle
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.Inet4Address
import kotlin.io.encoding.Base64

/**
 * Pairs with a device on the same network. Both show six digits, as for a copy, and once the person has compared them
 * on each, the two tell each other who they are and keep a key for every later sync.
 */
public class LanPairHost(
    private val ioDispatcher: CoroutineDispatcher,
    private val advertiser: LanAdvertiser,
    private val devices: PairedDevices,
    /** What the other device calls this one. */
    private val name: String,
    private val localAddress: () -> Inet4Address?,
) : PairHost {
    override suspend fun pair(
        onStep: (CopyStep) -> Unit,
        confirmed: suspend () -> Unit,
    ): PairedDevice =
        withContext(ioDispatcher) {
            val address = localAddress() ?: throw CopyUnavailableException()
            var advertised: AutoCloseable? = null
            try {
                val me = WhoDto(devices.me().value, name)
                serveOnce(
                    address,
                    routes = { paired -> pairRoutes(me, { onStep(CopyStep.Found(it)) }, confirmed, paired) },
                    onReady = {
                        advertised = advertiser.advertise(it, device = null)
                        onStep(CopyStep.Ready(it))
                    },
                )
            } catch (_: IOException) {
                throw CopyUnavailableException()
            } finally {
                advertised?.close()
            }
        }

    private fun Application.pairRoutes(
        me: WhoDto,
        onCode: (String) -> Unit,
        confirmed: suspend () -> Unit,
        paired: CompletableDeferred<PairedDevice>,
    ) {
        val exchange = CodeExchange(CONTEXT)
        // A device that leaves while the person is still comparing the digits isn't kept.
        install(HttpRequestLifecycle) { cancelCallOnClose = true }
        routing {
            codeRoutes("/pair", exchange, onCode)
            post("/pair/device") {
                val key = if (isFrom(exchange)) exchange.key("key") else null
                val them = key?.let { readBytes(MAX_BYTES)?.let { sealed -> opened(key, sealed) } }
                if (key == null || them == null) {
                    call.respond(HttpStatusCode.Forbidden)
                } else {
                    try {
                        confirmed()
                        val device =
                            PairedDevice(
                                DeviceId(them.id),
                                them.name.take(MAX_NAME),
                                DeviceKey(Base64.encode(exchange.key("device"))),
                            )
                        // Before the other is told, as it can't tell whether its answer was the last thing to fail.
                        devices.save(device)
                        val answer = Json.encodeToString(me).encodeToByteArray()
                        call.respondBytes(
                            SealedMessage.seal(key, "$CONTEXT host", answer),
                            ContentType.Application.OctetStream,
                        )
                        paired.complete(device)
                    } catch (e: Exception) {
                        // Whatever went wrong, Ktor answers the other device, and this one is told.
                        paired.completeExceptionally(CopyFailedException())
                        throw e
                    }
                }
            }
        }
    }

    private fun opened(
        key: ByteArray,
        sealed: ByteArray,
    ): WhoDto? =
        try {
            SealedMessage
                .open(key, "$CONTEXT guest", sealed)
                ?.let { Json.decodeFromString<WhoDto>(it.decodeToString()) }
        } catch (_: IllegalArgumentException) {
            null
        }

    @Serializable
    private class WhoDto(
        val id: String,
        val name: String,
    )

    private companion object {
        /** As in the Mac's TvLink.swift. */
        const val CONTEXT = "zapitch-pair-1"
        const val MAX_BYTES = 4_096L
        const val MAX_NAME = 60
    }
}
