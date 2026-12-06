package app.zapitch.pairing

import app.zapitch.presentation.pairing.PairingHost
import app.zapitch.presentation.pairing.PairingUnavailableException
import app.zapitch.presentation.pairing.SignInSubmission
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.Inet4Address
import java.security.SecureRandom
import java.util.Base64
import kotlin.time.Duration.Companion.milliseconds

/**
 * Serves a form to phones on the same network. Nothing leaves the network, and the form encrypts what's typed with a
 * key that only exists in the QR code.
 */
public class LanPairingHost(
    private val page: PairingPage,
    private val ioDispatcher: CoroutineDispatcher,
    private val localAddress: () -> Inet4Address?,
) : PairingHost {
    override suspend fun receive(onReady: (address: String) -> Unit): SignInSubmission =
        withContext(ioDispatcher) {
            val host = localAddress()?.hostAddress ?: throw PairingUnavailableException()
            val key = ByteArray(SealedSubmission.KEY_BYTES).also(SecureRandom()::nextBytes)
            val result = CompletableDeferred<SignInSubmission>()
            // Bound to one address and a random port, rather than to every network.
            val server = embeddedServer(CIO, port = 0, host = host) { pairingRoutes(page, key, result) }
            try {
                server.startSuspend(wait = false)
                val port =
                    server.engine
                        .resolvedConnectors()
                        .first()
                        .port
                onReady("http://$host:$port/#${encode(key)}")
                result.await().also { delay(RESPONSE_GRACE) }
            } catch (_: IOException) {
                throw PairingUnavailableException()
            } finally {
                withContext(NonCancellable) { server.stopSuspend(0, STOP_TIMEOUT_MILLIS) }
                key.fill(0)
            }
        }

    private fun encode(key: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(key)

    private companion object {
        /** Lets the phone receive its confirmation before the server goes away. */
        val RESPONSE_GRACE = 500.milliseconds
        const val STOP_TIMEOUT_MILLIS = 500L
    }
}
