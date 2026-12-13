package app.zapitch.pairing

import app.zapitch.presentation.backup.BackupOffer
import app.zapitch.presentation.backup.BackupUnavailableException
import app.zapitch.presentation.backup.RecoveryCode
import app.zapitch.presentation.pairing.PairingUnavailableException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** A backup saved on a phone, and given back. */
class LanBackupTest {
    private val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
    private val client = HttpClient.newHttpClient()
    private val backupPage = BackupPage("<Title>", "Why", "Save")
    private val restorePage =
        RestorePage("Title", "<Loading>", "File", "Code", "Send", "Sent", "Wrong code", "Wrong file", "Failed")

    private suspend fun get(url: String): HttpResponse<ByteArray> =
        withContext(Dispatchers.IO) {
            client.send(HttpRequest.newBuilder(URI(url)).build(), HttpResponse.BodyHandlers.ofByteArray())
        }

    private fun root(address: String) = address.substringBeforeLast('/')

    @Test
    fun aPhoneSavesAFileThatOnlyTheCodeOnTheTvOpens() =
        runBlocking {
            supervisorScope {
                val ready = CompletableDeferred<String>()
                val taken = AtomicInteger()
                val host = LanBackupHost(backupPage, Dispatchers.IO) { loopback }
                val backup = host.seal("secret")
                val offering = async { host.offer(backup, ready::complete, taken::incrementAndGet) }
                val offer = BackupOffer(ready.await(), backup.code)

                val page = get(offer.address)
                val html = page.body().decodeToString()
                assertTrue("&lt;Title&gt;" in html && "{{" !in html)
                val policy = page.headers().firstValue("Content-Security-Policy").orElse("")
                assertTrue("default-src 'none'" in policy)
                assertFalse(offer.code in html || RecoveryCode.shown(offer.code) in html, "it's read off the TV")
                assertFalse(
                    offer.code in offer.address || offer.code in offer.toString() || offer.code in backup.toString(),
                )
                assertEquals(0, taken.get())

                val link = html.substringAfter("class=\"button\" href=\"").substringBefore('"')
                // Phones may look first, then ask again to save.
                repeat(2) {
                    val file = get(root(offer.address) + link)
                    val name = file.headers().firstValue("Content-Disposition").orElse("")
                    assertTrue(name.startsWith("attachment") && ".zapitch" in name, name)
                    assertEquals(
                        "secret",
                        assertIs<BackupFile.Opened.Text>(BackupFile.open(file.body(), offer.code)).text,
                    )
                }
                assertEquals(2, taken.get())
                assertEquals(200, get(root(offer.address) + "/page.css").statusCode())
                listOf("/", "/file", "/other/file").forEach {
                    assertEquals(404, get(root(offer.address) + it).statusCode(), it)
                }
                offering.cancelAndJoin()
                assertFailsWith<ConnectException> { get(offer.address) }
            }
            Unit
        }

    @Test
    fun withoutANetworkThereIsNothingToScan() {
        assertFailsWith<BackupUnavailableException> {
            runBlocking { LanBackupHost(backupPage, Dispatchers.IO) { null }.run { offer(seal(""), {}, {}) } }
        }
        assertFailsWith<PairingUnavailableException> {
            runBlocking { LanRestoreHost(restorePage, Dispatchers.IO) { null }.receive {} }
        }
    }

    private fun message(
        typed: String,
        file: ByteArray,
    ) = byteArrayOf(typed.length.toByte()) + typed.toByteArray() + file

    private suspend fun submit(
        address: String,
        message: ByteArray,
        key: ByteArray = Base64.getUrlDecoder().decode(address.substringAfter('#')),
    ): Int =
        withContext(Dispatchers.IO) {
            val nonce = ByteArray(12) { it.toByte() }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            cipher.updateAAD("zapitch-restore-1".toByteArray())
            val body = HttpRequest.BodyPublishers.ofByteArray(nonce + cipher.doFinal(message))
            val request = HttpRequest.newBuilder(URI(address.substringBefore('#') + "submit")).POST(body).build()
            client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
        }

    @Test
    fun aPhoneIsToldWhatIsWrongUntilItSendsTheRightFileAndCode() =
        runBlocking {
            supervisorScope {
                val ready = CompletableDeferred<String>()
                val host = LanRestoreHost(restorePage, Dispatchers.IO) { loopback }
                val receiving = async { host.receive(ready::complete) }
                val address = ready.await()
                val code = "0123456789ABCDEFGHJK"
                val large = "secret".repeat(400_000)
                val file = BackupFile.seal(large, code)

                val typos = List(12) { submit(address, message("0000-0000-0000-0000-0000", file)) }
                assertEquals(setOf(422), typos.toSet(), "a person may try as often as they need")
                assertEquals(422, submit(address, message("", file)))
                assertEquals(415, submit(address, message(code, ByteArray(400))))
                assertEquals(403, submit(address, message(code, file), key = ByteArray(32)))
                assertEquals(403, submit(address, ByteArray(0)))
                assertEquals(403, submit(address, byteArrayOf(90, 1)))
                assertFalse(receiving.isCompleted)
                assertEquals(204, submit(address, message(" o123-4567 89ab-cdef-ghjk", file)))
                assertEquals(large, receiving.await())
            }
            Unit
        }

    @Test
    fun theRestorePageServesWhatItNeeds() =
        runBlocking {
            supervisorScope {
                val ready = CompletableDeferred<String>()
                val host = LanRestoreHost(restorePage, Dispatchers.IO) { loopback }
                val receiving = async { host.receive(ready::complete) }
                val base = ready.await().substringBefore('#')
                assertTrue("&lt;Loading&gt;" in get(base).body().decodeToString())
                val files =
                    listOf("restore.js", "seal.js", "page.css", "form.json", "noble/aes.js", "noble/_polyval.js")
                files.forEach { assertEquals(200, get(base + it).statusCode(), it) }
                assertEquals(404, get(base + "page.js").statusCode())
                receiving.cancelAndJoin()
            }
            Unit
        }
}
