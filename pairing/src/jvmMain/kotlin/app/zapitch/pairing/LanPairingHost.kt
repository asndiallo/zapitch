package app.zapitch.pairing

import app.zapitch.presentation.pairing.PairingHost
import app.zapitch.presentation.pairing.PairingUnavailableException
import app.zapitch.presentation.pairing.SignInSubmission
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json
import java.net.Inet4Address

/** Serves the sign-in form to phones on the same network. */
public class LanPairingHost(
    private val page: PairingPage,
    private val ioDispatcher: CoroutineDispatcher,
    private val localAddress: () -> Inet4Address?,
) : PairingHost<SignInSubmission> {
    override suspend fun receive(onReady: (address: String) -> Unit): SignInSubmission =
        PhonePage(
            html = "index.html",
            script = "page.js",
            loading = page.loading,
            form = Json.encodeToString(page.form()),
            maxBytes = MAX_BYTES,
            context = SealedSubmission.CONTEXT,
        ) { message ->
            SealedSubmission.read(message)?.let { PhonePage.Answer.Accepted(it) } ?: PhonePage.Answer.Invalid
        }.receive(localAddress(), ioDispatcher, ::PairingUnavailableException, onReady)

    private companion object {
        const val MAX_BYTES = 16_384L
    }
}
