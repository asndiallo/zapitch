package app.zapitch.tv.platform

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import app.zapitch.pairing.LanAdvertiser

/**
 * Announces this TV on the local network, as Bonjour does. The address is in the announcement, so the other device has
 * nothing more to look up. Without it, as on a network that blocks announcements, the address can still be typed.
 */
class NsdAdvertiser(
    context: Context,
) : LanAdvertiser {
    private val nsd = context.getSystemService(NsdManager::class.java)

    override fun advertise(hostAndPort: String): AutoCloseable {
        val service =
            NsdServiceInfo().apply {
                serviceName = Build.MODEL
                serviceType = SERVICE_TYPE
                port = hostAndPort.substringAfterLast(':').toInt()
                setAttribute(ADDRESS, hostAndPort)
            }
        val listener = Listener()
        nsd.registerService(service, NsdManager.PROTOCOL_DNS_SD, listener)
        return AutoCloseable {
            try {
                nsd.unregisterService(listener)
            } catch (_: IllegalArgumentException) {
                // The announcement failed, and Android has forgotten about it already.
            }
        }
    }

    /** There's nothing to do about a failure: the address is on screen too. */
    private class Listener : NsdManager.RegistrationListener {
        override fun onServiceRegistered(service: NsdServiceInfo) = Unit

        override fun onRegistrationFailed(
            service: NsdServiceInfo,
            error: Int,
        ) = Unit

        override fun onServiceUnregistered(service: NsdServiceInfo) = Unit

        override fun onUnregistrationFailed(
            service: NsdServiceInfo,
            error: Int,
        ) = Unit
    }

    private companion object {
        // Both as in the Mac's TvBrowser.swift.
        const val SERVICE_TYPE = "_zapitch._tcp"
        const val ADDRESS = "address"
    }
}
