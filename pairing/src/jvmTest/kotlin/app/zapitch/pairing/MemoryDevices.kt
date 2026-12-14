package app.zapitch.pairing

import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.PairedDevice
import app.zapitch.domain.port.PairedDevices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class MemoryDevices(
    vararg paired: PairedDevice,
) : PairedDevices {
    val known = MutableStateFlow(paired.toList())
    var refuses = false

    override suspend fun me() = DeviceId("tv")

    override fun devices() = known

    override suspend fun save(device: PairedDevice) {
        check(!refuses) { "Refused" }
        known.update { all -> all.filter { it.id != device.id } + device }
    }

    override suspend fun remove(id: DeviceId) = known.update { all -> all.filter { it.id != id } }
}
