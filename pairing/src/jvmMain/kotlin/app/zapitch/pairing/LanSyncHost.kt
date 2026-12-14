package app.zapitch.pairing

import app.zapitch.domain.port.PairedDevices
import app.zapitch.presentation.sync.SyncHost
import app.zapitch.presentation.sync.SyncTalk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.Inet4Address
import kotlin.time.Duration.Companion.seconds

/**
 * Listens for paired devices on this one's private address, and again on the next when the network changes. Without a
 * paired device there's nothing to hear, so nothing listens.
 */
public class LanSyncHost(
    private val ioDispatcher: CoroutineDispatcher,
    private val advertiser: LanAdvertiser,
    private val devices: PairedDevices,
    private val talk: SyncTalk,
    private val addresses: Flow<Inet4Address?>,
) : SyncHost {
    override suspend fun serve(): Unit =
        withContext(ioDispatcher) {
            combine(addresses, devices.devices()) { address, paired -> address.takeIf { paired.isNotEmpty() } }
                .distinctUntilChanged()
                .collectLatest { address -> if (address != null) listen(address) }
        }

    private suspend fun listen(address: Inet4Address) {
        val me = devices.me()
        while (true) {
            var advertised: AutoCloseable? = null
            try {
                serveOnce<Unit>(
                    address,
                    routes = { _ ->
                        syncRoutes({ id -> devices.devices().first().find { it.id.value == id } }, talk)
                    },
                    onReady = { advertised = advertiser.advertise(it, me) },
                )
            } catch (_: IOException) {
                // The address may be gone, with news of it on the way.
                delay(RETRY)
            } finally {
                advertised?.close()
            }
        }
    }

    private companion object {
        val RETRY = 10.seconds
    }
}
