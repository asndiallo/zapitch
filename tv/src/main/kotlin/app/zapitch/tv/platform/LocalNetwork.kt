package app.zapitch.tv.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import java.net.Inet4Address

/** This device's address on the Wi-Fi or wired network it's using. */
class LocalNetwork(
    context: Context,
) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    /** Private addresses only, so nothing is ever offered to the internet. */
    fun address(): Inet4Address? = connectivity.getLinkProperties(connectivity.activeNetwork)?.privateAddress()

    /** [address], and again each time the network changes. */
    fun addresses(): Flow<Inet4Address?> =
        callbackFlow {
            val changes =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onLinkPropertiesChanged(
                        network: Network,
                        properties: LinkProperties,
                    ) {
                        trySend(properties.privateAddress())
                    }

                    override fun onLost(network: Network) {
                        trySend(null)
                    }
                }
            connectivity.registerDefaultNetworkCallback(changes)
            awaitClose { connectivity.unregisterNetworkCallback(changes) }
        }.conflate().distinctUntilChanged()

    private fun LinkProperties.privateAddress(): Inet4Address? =
        linkAddresses
            .map { it.address }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }
}
