package app.zapitch.data

import app.zapitch.data.update.ReleaseDownload
import app.zapitch.domain.model.ReleaseFile
import app.zapitch.domain.model.UpdateException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import java.io.File
import java.security.MessageDigest
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class ReleaseDownloadTest {
    private val folder = createTempDirectory().toFile()
    private val target = File(folder, "updates/zapitch.apk")
    private val content = ByteArray(300_000) { (it % 251).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun download(
        served: ByteArray = content,
        status: HttpStatusCode = HttpStatusCode.OK,
    ) = ReleaseDownload(HttpClient(MockEngine { respond(served, status) }), Dispatchers.Unconfined)

    private val file = ReleaseFile("https://example.com/zapitch.apk", content.size.toLong(), sha)

    @Test
    fun keepsTheFileThatWasPublished() =
        runTest {
            val progress = mutableListOf<Float>()
            download().download(file, target) { progress += it }
            assertContentEquals(content, target.readBytes())
            assertEquals(1f, progress.last())
            assertEquals(progress.sorted(), progress)
            // Once per percent at most, so the screen isn't redrawn for every few kilobytes.
            assert(progress.size <= 101)
        }

    @Test
    fun throwsAwayAnythingElse() =
        runTest {
            val changed = content.copyOf().also { it[1000] = 0x7f }
            assertFailsWith<UpdateException.Corrupt> { download(changed).download(file, target) {} }
            assertFalse(target.exists())
            assertFailsWith<UpdateException.Corrupt> { download(content + 1).download(file, target) {} }
            assertFalse(target.exists())
            assertFailsWith<UpdateException.Corrupt> { download(content.copyOf(1000)).download(file, target) {} }
            assertFalse(target.exists())
        }

    @Test
    fun aFailedRequestIsUnreachable() =
        runTest {
            assertFailsWith<UpdateException.Unreachable> {
                download(status = HttpStatusCode.InternalServerError).download(file, target) {}
            }
            assertFalse(target.exists())
        }
}
