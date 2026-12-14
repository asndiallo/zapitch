package app.zapitch.core

import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.DeviceKey
import app.zapitch.domain.model.PairedDevice
import app.zapitch.domain.port.PairedDevices
import app.zapitch.presentation.sync.SyncReply
import app.zapitch.presentation.sync.SyncTalk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A TV this device is kept the same as. [key] is base64. Not a data class, so nothing logs it. */
public class PairedTv(
    public val id: String,
    public val name: String,
    public val key: String,
)

/**
 * What `Syncing.swift` does the networking for, in types Swift can read. What can fail says so, as an exception Swift
 * isn't told of closes the app.
 */
public class AppleSync internal constructor(
    private val devices: PairedDevices,
    private val talk: SyncTalk,
) {
    public fun tvs(): Flow<List<PairedTv>> =
        devices.devices().map { all -> all.map { PairedTv(it.id.value, it.name, it.key.base64) } }

    /** As [SyncTalk.changes]. */
    public fun changes(): Flow<Long> = talk.changes()

    @Throws(Exception::class)
    public suspend fun me(): String = devices.me().value

    @Throws(Exception::class)
    public suspend fun keep(tv: PairedTv): Unit =
        devices.save(PairedDevice(DeviceId(tv.id), tv.name, DeviceKey(tv.key)))

    @Throws(Exception::class)
    public suspend fun forget(id: String): Unit = devices.remove(DeviceId(id))

    /** As [SyncTalk.start]. */
    @Throws(Exception::class)
    public suspend fun start(): String = talk.start()

    /** As [SyncTalk.reply]. */
    @Throws(Exception::class)
    public suspend fun reply(said: String): SyncReply? = talk.reply(said)
}
