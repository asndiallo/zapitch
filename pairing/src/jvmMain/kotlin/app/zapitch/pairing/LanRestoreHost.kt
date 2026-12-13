package app.zapitch.pairing

import app.zapitch.pairing.PhonePage.Answer
import app.zapitch.presentation.backup.RecoveryCode
import app.zapitch.presentation.pairing.PairingHost
import app.zapitch.presentation.pairing.PairingUnavailableException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json
import java.net.Inet4Address

/** Asks phones on the same network for a backup and its recovery code, and gives what's in it. */
public class LanRestoreHost(
    private val page: RestorePage,
    private val ioDispatcher: CoroutineDispatcher,
    private val localAddress: () -> Inet4Address?,
) : PairingHost<String> {
    override suspend fun receive(onReady: (address: String) -> Unit): String =
        PhonePage(
            html = "restore.html",
            script = "restore.js",
            loading = page.loading,
            form = Json.encodeToString(page),
            maxBytes = MAX_BYTES,
            context = CONTEXT,
            read = ::read,
        ).receive(localAddress(), ioDispatcher, ::PairingUnavailableException, onReady)

    /** One byte with the length of the code as typed, the code, then the file. */
    private fun read(message: ByteArray): Answer<String> {
        val start = 1 + (message.firstOrNull() ?: return Answer.Invalid)
        if (start !in 1..message.size) return Answer.Invalid
        val code = RecoveryCode.of(message.copyOfRange(1, start).decodeToString())
        // Said of the file before the code, as no code opens the wrong one.
        return when (val opened = BackupFile.open(message.copyOfRange(start, message.size), code.orEmpty())) {
            is BackupFile.Opened.Text -> Answer.Accepted(opened.text)
            BackupFile.Opened.WrongCode -> Answer.Refused(HttpStatusCode.UnprocessableEntity)
            BackupFile.Opened.WrongFile -> Answer.Refused(HttpStatusCode.UnsupportedMediaType)
        }
    }

    private companion object {
        /** Must match `restore.js`. */
        const val CONTEXT = "zapitch-restore-1"

        /** A profile that kept everything it could takes about 1 MB. */
        const val MAX_BYTES = 16L shl 20
    }
}
