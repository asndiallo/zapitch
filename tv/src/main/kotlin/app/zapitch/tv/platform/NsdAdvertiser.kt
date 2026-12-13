package app.zapitch.tv.platform

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import app.zapitch.domain.model.DeviceId
import app.zapitch.pairing.LanAdvertiser

/**
 * Announces this TV on the local network, as Bonjour does. The address is in the announcement, so the other device has
 * nothing more to look up. Without it, as on a network that blocks announcements, the address can still be typed.
 */
class NsdAdvertiser(
    context: Context,
    private val service: LanService,
) : LanAdvertiser {
    private val nsd = context.getSystemService(NsdManager::class.java)

    override fun advertise(
        hostAndPort: String,
        device: DeviceId?,
    ): AutoCloseable {
        val announced =
            NsdServiceInfo().apply {
                serviceName = Build.MODEL
                serviceType = service.type
                port = hostAndPort.substringAfterLast(':').toInt()
                setAttribute(ADDRESS, hostAndPort)
                device?.let { setAttribute(DEVICE, it.value) }
            }
        val listener = Listener()
        nsd.registerService(announced, NsdManager.PROTOCOL_DNS_SD, listener)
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
        const val ADDRESS = "address"
        const val DEVICE = "device"
    }
}
