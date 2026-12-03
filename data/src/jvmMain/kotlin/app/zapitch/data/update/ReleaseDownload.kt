package app.zapitch.data.update

import app.zapitch.domain.model.ReleaseFile
import app.zapitch.domain.model.UpdateException
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Streams a release's file to disk, so it never sits whole in memory, and keeps it only if it's exactly the published
 * file: same size and same SHA-256.
 */
public class ReleaseDownload(
    private val client: HttpClient,
    private val io: CoroutineDispatcher,
) {
    public suspend fun download(
        file: ReleaseFile,
        to: File,
        progress: (Float) -> Unit,
    ): Unit =
        withContext(io) {
            try {
                write(file, to, progress)
            } catch (e: Throwable) {
                to.delete()
                throw when (e) {
                    is UpdateException, is CancellationException -> e
                    is IOException -> UpdateException.Unreachable()
                    else -> e
                }
            }
        }

    private suspend fun write(
        file: ReleaseFile,
        to: File,
        progress: (Float) -> Unit,
    ) {
        val sha256 = MessageDigest.getInstance("SHA-256")
        var written = 0L
        var percent = -1
        to.parentFile?.mkdirs()
        client.prepareGet(file.url) { header("User-Agent", "Zapitch") }.execute { response ->
            if (!response.status.isSuccess()) throw UpdateException.Unreachable()
            val body = response.bodyAsChannel()
            val buffer = ByteArray(BUFFER_BYTES)
            to.outputStream().use { out ->
                while (true) {
                    val read = body.readAvailable(buffer)
                    if (read < 0) break
                    written += read
                    // A file larger than published isn't the release, and could fill the TV's storage.
                    if (written > file.bytes) throw UpdateException.Corrupt()
                    sha256.update(buffer, 0, read)
                    out.write(buffer, 0, read)
                    val now = (written * 100 / file.bytes.coerceAtLeast(1)).toInt()
                    if (now != percent) {
                        percent = now
                        progress(now / 100f)
                    }
                }
            }
        }
        val hex = sha256.digest().joinToString("") { "%02x".format(it) }
        if (written != file.bytes || hex != file.sha256) throw UpdateException.Corrupt()
    }

    private companion object {
        const val BUFFER_BYTES = 64 * 1024
    }
}
