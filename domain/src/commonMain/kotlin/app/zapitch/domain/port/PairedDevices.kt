package app.zapitch.domain.port

import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.PairedDevice
import kotlinx.coroutines.flow.Flow

/** The devices this one is kept the same as. Their keys are kept like logins. */
public interface PairedDevices {
    /** What this device is called by the others. It stays the same. */
    public suspend fun me(): DeviceId

    public fun devices(): Flow<List<PairedDevice>>

    /** Replaces the one with the same id, as when a device is paired again. */
    public suspend fun save(device: PairedDevice)

    public suspend fun remove(id: DeviceId)
}
