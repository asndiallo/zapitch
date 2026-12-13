package app.zapitch.tv

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.zapitch.pairing.BackupPage
import app.zapitch.pairing.LanBackupHost
import app.zapitch.pairing.LanPairingHost
import app.zapitch.pairing.LanRestoreHost
import app.zapitch.pairing.PairingPage
import app.zapitch.pairing.RestorePage
import app.zapitch.presentation.backup.BackupOffer
import app.zapitch.presentation.pairing.PairingHost
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URL

/** Packaging can drop files, so the page is followed from the installed app, link by link. */
@RunWith(AndroidJUnit4::class)
class PairingPageTest {
    private val page = PairingPage("T", "L", "S", "S", "F", methodLabel = { it.name }, fieldLabel = { it.name })
    private val links = Regex("""(?:href|src|from|fetch\()[ =]*["']([^"':]+)["']""")

    private val loopback = { InetAddress.getByName("127.0.0.1") as Inet4Address }

    @Test
    fun everyFileTheSignInPageNeedsIsInTheApp() =
        assertServes(
            listOf("/page.js", "/seal.js", "/page.css", "/form.json", "/noble/_polyval.js"),
            LanPairingHost(page, Dispatchers.IO, loopback),
        )

    @Test
    fun everyFileTheRestorePageNeedsIsInTheApp() =
        assertServes(
            listOf("/restore.js", "/seal.js", "/page.css", "/form.json", "/noble/_polyval.js"),
            LanRestoreHost(RestorePage("T", "L", "F", "C", "S", "S", "W", "W", "F"), Dispatchers.IO, loopback),
        )

    @Test
    fun theBackupPageLeadsToAFile() =
        runBlocking {
            val ready = CompletableDeferred<BackupOffer>()
            val host = LanBackupHost(BackupPage("T", "E", "S"), Dispatchers.IO, loopback)
            val server = launch { host.offer({ "secret" }, { ready.complete(it) }, {}) }
            val address = URL(ready.await().address)
            val found = links.findAll(fetch(address)).map { it.groupValues[1] }.toList()
            assertEquals(2, found.size)
            found.forEach { fetch(URL(address, it)) }
            server.cancelAndJoin()
        }

    private fun assertServes(
        expected: List<String>,
        host: PairingHost<*>,
    ) = runBlocking {
        val address = CompletableDeferred<String>()
        val server = launch { host.receive { address.complete(it) } }
        val visited = mutableSetOf<String>()
        val pending = ArrayDeque(listOf(URL(address.await().substringBefore('#'))))
        while (pending.isNotEmpty()) {
            val url = pending.removeFirst()
            if (!visited.add(url.path)) continue
            val text = fetch(url)
            val scripts = url.path == "/" || url.path.endsWith(".js")
            // Examples in comments also look like imports.
            val code = text.lines().filterNot { it.trimStart().startsWith("*") }.joinToString("\n")
            if (scripts) links.findAll(code).mapTo(pending) { URL(url, it.groupValues[1]) }
            pending.removeAll { it.path == "/submit" }
        }
        server.cancelAndJoin()
        assertTrue("followed $visited", visited.containsAll(expected))
    }

    private suspend fun fetch(url: URL): String =
        withContext(Dispatchers.IO) {
            val connection = url.openConnection() as HttpURLConnection
            assertEquals("$url", 200, connection.responseCode)
            connection.inputStream.bufferedReader().readText()
        }
}
