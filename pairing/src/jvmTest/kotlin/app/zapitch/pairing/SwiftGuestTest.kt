package app.zapitch.pairing

import app.zapitch.domain.model.DeviceId
import app.zapitch.presentation.copy.CopyStep
import app.zapitch.presentation.sync.SyncReply
import app.zapitch.presentation.sync.SyncTalk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.BufferedReader
import java.net.Inet4Address
import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The Mac's own code against this one, which `scripts/check-tv-links.sh` builds and names in ZAPITCH_SWIFT_GUEST.
 * Without it there's nothing to try.
 */
class SwiftGuestTest {
    private val program: String? = System.getenv("ZAPITCH_SWIFT_GUEST")
    private val loopback = InetAddress.getByName("127.0.0.1") as Inet4Address
    private val silent = LanAdvertiser { _, _ -> AutoCloseable {} }

    /** What it prints is one answer a line. */
    private fun guest(vararg arguments: String): BufferedReader =
        ProcessBuilder(checkNotNull(program), *arguments)
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start()
            .inputReader()

    @Test
    fun aMacUnderstandsACopy() {
        if (program == null) return
        runBlocking {
            val mac = CompletableDeferred<BufferedReader>()
            val code = CompletableDeferred<String>()
            LanCopyHost(Dispatchers.IO, silent) { loopback }.send(
                text = { "Été" },
                onStep = {
                    when (it) {
                        is CopyStep.Ready -> mac.complete(guest("copy", it.address))
                        is CopyStep.Found -> code.complete(it.code)
                    }
                },
                confirmed = {},
            )
            assertEquals(code.await(), mac.await().readLine())
            assertEquals("Été", mac.await().readLine())
        }
    }

    @Test
    fun aMacPairsThenSyncs() {
        if (program == null) return
        runBlocking {
            val devices = MemoryDevices()
            val mac = CompletableDeferred<BufferedReader>()
            val code = CompletableDeferred<String>()
            val pairing =
                async {
                    LanPairHost(Dispatchers.IO, silent, devices, "Salon d'été") { loopback }.pair(
                        onStep = {
                            when (it) {
                                is CopyStep.Ready -> mac.complete(guest("pair", it.address, "mac", "Bureau"))
                                is CopyStep.Found -> code.complete(it.code)
                            }
                        },
                        confirmed = {},
                    )
                }
            val paired = pairing.await()
            assertEquals(code.await(), mac.await().readLine())
            assertEquals("tv Salon d'été", mac.await().readLine())
            assertEquals(paired.key.base64, mac.await().readLine())
            assertEquals(DeviceId("mac") to "Bureau", paired.id to paired.name)

            val address = MutableStateFlow<String?>(null)
            val echo =
                object : SyncTalk {
                    override suspend fun start() = ""

                    override suspend fun reply(said: String) =
                        if (said == "newer") null else SyncReply("${said.length} $said".take(40), done = true)
                }
            val host =
                LanSyncHost(
                    Dispatchers.IO,
                    { at, _ -> AutoCloseable {}.also { address.value = at } },
                    devices,
                    echo,
                    MutableStateFlow(loopback),
                )
            val serving = launch { host.serve() }
            val lines = guest("sync", address.filterNotNull().first(), "mac", paired.key.base64).readLines()
            assertEquals(listOf("3 été", "3000000 ${"x".repeat(32)}", "notUnderstood", "refused"), lines)
            serving.cancelAndJoin()
        }
    }
}
