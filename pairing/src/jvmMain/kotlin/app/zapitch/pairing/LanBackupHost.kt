package app.zapitch.pairing

import app.zapitch.presentation.backup.BackupHost
import app.zapitch.presentation.backup.BackupUnavailableException
import app.zapitch.presentation.backup.RecoveryCode
import app.zapitch.presentation.backup.SealedBackup
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.server.application.Application
import io.ktor.server.response.header
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.util.escapeHTML
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.Inet4Address
import java.security.SecureRandom
import java.time.LocalDate
import java.util.Base64

/**
 * Lets phones on the same network save a backup. It's served already encrypted, and its code is only ever on this
 * device's screen, so whoever reads the traffic has nothing they can open.
 */
public class LanBackupHost(
    private val page: BackupPage,
    private val ioDispatcher: CoroutineDispatcher,
    private val localAddress: () -> Inet4Address?,
) : BackupHost {
    private val random = SecureRandom()

    override suspend fun seal(text: String): SealedBackup =
        withContext(ioDispatcher) {
            val code = RecoveryCode.make(random::nextInt)
            SealedBackup(BackupFile.seal(text, code, random), code)
        }

    override suspend fun offer(
        backup: SealedBackup,
        onReady: (address: String) -> Unit,
        onTaken: () -> Unit,
    ): Unit =
        withContext(ioDispatcher) {
            val address = localAddress() ?: throw BackupUnavailableException()
            // Only who sees the QR code finds it, though it would do them no good.
            val token =
                Base64.getUrlEncoder().withoutPadding().encodeToString(
                    ByteArray(TOKEN_BYTES).also(random::nextBytes),
                )
            try {
                // Until it's cancelled: phones may ask twice, first to look and then to save.
                serveOnce<Unit>(
                    address,
                    routes = { routes(token, backup.file, onTaken) },
                    onReady = { onReady("http://$it/$token") },
                )
            } catch (_: IOException) {
                throw BackupUnavailableException()
            }
        }

    private fun Application.routes(
        token: String,
        file: ByteArray,
        onTaken: () -> Unit,
    ) {
        strictHeaders()
        val name = "Zapitch ${LocalDate.now()}.zapitch"
        routing {
            get("/$token") {
                val html =
                    resource("backup.html")
                        .decodeToString()
                        .replace("{{title}}", page.title.escapeHTML())
                        .replace("{{explanation}}", page.explanation.escapeHTML())
                        .replace("{{save}}", page.save.escapeHTML())
                        .replace("{{file}}", "/$token/file")
                call.respondText(html, ContentType.Text.Html)
            }
            get("/page.css") { call.respondBytes(resource("page.css"), ContentType.Text.CSS) }
            get("/$token/file") {
                val attachment =
                    ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, name)
                call.response.header(HttpHeaders.ContentDisposition, attachment.toString())
                call.respondBytes(file, ContentType.Application.OctetStream)
                onTaken()
            }
        }
    }

    private companion object {
        const val TOKEN_BYTES = 16
    }
}
