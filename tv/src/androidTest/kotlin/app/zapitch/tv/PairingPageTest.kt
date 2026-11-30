package app.zapitch.tv

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.zapitch.pairing.LanPairingHost
import app.zapitch.pairing.PairingPage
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

    @Test
    fun everyFileThePageNeedsIsInTheApp() =
        runBlocking {
            val address = CompletableDeferred<String>()
            val host =
                LanPairingHost(page, Dispatchers.IO) { InetAddress.getByName("127.0.0.1") as Inet4Address }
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
            assertTrue("followed $visited", visited.containsAll(listOf("/page.js", "/form.json", "/noble/_polyval.js")))
        }

    private suspend fun fetch(url: URL): String =
        withContext(Dispatchers.IO) {
            val connection = url.openConnection() as HttpURLConnection
            assertEquals("$url", 200, connection.responseCode)
            connection.inputStream.bufferedReader().readText()
        }
}
