package app.zapitch.pairing

import app.zapitch.domain.model.DeviceId

/** Lets devices on the same network find this one at [advertise]'s address, until what it returns is closed. */
public fun interface LanAdvertiser {
    /** [device] is this one's id, for those that are paired with it. */
    public fun advertise(
        hostAndPort: String,
        device: DeviceId?,
    ): AutoCloseable
}
