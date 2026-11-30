package app.zapitch.tv.platform

import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet4Address

/** This device's address on the Wi-Fi or wired network it's using. */
class LocalNetwork(
    context: Context,
) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    /** Private addresses only, so nothing is ever offered to the internet. */
    fun address(): Inet4Address? =
        connectivity
            .getLinkProperties(connectivity.activeNetwork)
            ?.linkAddresses
            ?.map { it.address }
            ?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { it.isSiteLocalAddress }
}
