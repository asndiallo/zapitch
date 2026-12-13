package app.zapitch.domain.model

import kotlin.jvm.JvmInline

/** One installation of the app, for the others it's paired with. */
@JvmInline
public value class DeviceId(
    public val value: String,
)

/** What two paired devices know, and nobody else, as base64. */
@JvmInline
public value class DeviceKey(
    public val base64: String,
) {
    override fun toString(): String = "DeviceKey(redacted)"
}

/** Another device of the same person, which this one is kept the same as. */
public data class PairedDevice(
    val id: DeviceId,
    val name: String,
    val key: DeviceKey,
)
