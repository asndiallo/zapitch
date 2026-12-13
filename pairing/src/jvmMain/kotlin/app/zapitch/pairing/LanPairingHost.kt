package app.zapitch.pairing

import app.zapitch.presentation.pairing.PairingHost
import app.zapitch.presentation.pairing.PairingUnavailableException
import app.zapitch.presentation.pairing.SignInSubmission
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.Inet4Address
import java.security.SecureRandom
import java.util.Base64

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
            val address = localAddress() ?: throw PairingUnavailableException()
            val key = ByteArray(SealedSubmission.KEY_BYTES).also(SecureRandom()::nextBytes)
            try {
                serveOnce(
                    address,
                    routes = { result -> pairingRoutes(page, key, result) },
                    onReady = { onReady("http://$it/#${encode(key)}") },
                )
            } catch (_: IOException) {
                throw PairingUnavailableException()
            } finally {
                key.fill(0)
            }
        }

    private fun encode(key: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(key)
}
