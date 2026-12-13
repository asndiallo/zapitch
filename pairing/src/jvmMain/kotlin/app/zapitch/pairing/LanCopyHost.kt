package app.zapitch.pairing

import app.zapitch.presentation.copy.CopyHost
import app.zapitch.presentation.copy.CopyStep
import app.zapitch.presentation.copy.CopyUnavailableException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.Inet4Address

/** Lets devices on the same network find this one at [advertise]'s address, until what it returns is closed. */
public fun interface LanAdvertiser {
    public fun advertise(hostAndPort: String): AutoCloseable
}

/** Gives a copy to a device on the same network. Nothing leaves the network, or is sent before the person agrees. */
public class LanCopyHost(
    private val ioDispatcher: CoroutineDispatcher,
    private val advertiser: LanAdvertiser,
    private val localAddress: () -> Inet4Address?,
) : CopyHost {
    override suspend fun send(
        text: suspend () -> String,
        onStep: (CopyStep) -> Unit,
        confirmed: suspend () -> Unit,
    ): Unit =
        withContext(ioDispatcher) {
            val address = localAddress() ?: throw CopyUnavailableException()
            val exchange = CopyExchange()
            var advertised: AutoCloseable? = null
            try {
                serveOnce(
                    address,
                    routes = { sent ->
                        copyRoutes(
                            exchange,
                            onCode = { onStep(CopyStep.Found(it)) },
                            sealed = {
                                confirmed()
                                exchange.seal(text())
                            },
                            sent = sent,
                        )
                    },
                    onReady = {
                        advertised = advertiser.advertise(it)
                        onStep(CopyStep.Ready(it))
                    },
                )
            } catch (_: IOException) {
                throw CopyUnavailableException()
            } finally {
                advertised?.close()
            }
        }
}
