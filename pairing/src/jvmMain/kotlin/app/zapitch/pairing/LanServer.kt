package app.zapitch.pairing

import io.ktor.server.application.Application
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import kotlin.time.Duration.Companion.milliseconds

/** Lets the other side receive its answer before the server goes away. */
private val RESPONSE_GRACE = 500.milliseconds
private const val STOP_TIMEOUT_MILLIS = 500L

/**
 * Serves [routes] on [address] until they complete the result, or this is cancelled. Bound to that one address and a
 * random port, rather than to every network.
 */
internal suspend fun <T> serveOnce(
    address: Inet4Address,
    routes: Application.(CompletableDeferred<T>) -> Unit,
    onReady: (hostAndPort: String) -> Unit,
): T {
    val host = checkNotNull(address.hostAddress)
    val result = CompletableDeferred<T>()
    val server = embeddedServer(CIO, port = 0, host = host) { routes(result) }
    try {
        server.startSuspend(wait = false)
        val port =
            server.engine
                .resolvedConnectors()
                .first()
                .port
        onReady("$host:$port")
        // Not await, which would skip the grace when the routes gave up.
        result.join()
        delay(RESPONSE_GRACE)
        return result.await()
    } finally {
        withContext(NonCancellable) { server.stopSuspend(0, STOP_TIMEOUT_MILLIS) }
    }
}
