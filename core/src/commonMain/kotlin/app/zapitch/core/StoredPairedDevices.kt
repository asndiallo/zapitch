package app.zapitch.core

import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.DeviceKey
import app.zapitch.domain.model.PairedDevice
import app.zapitch.domain.port.PairedDevices
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * All in one [SecretText], written once there's a device to keep. When it can't be read, this device is a new one to the
 * others, and pairs again.
 */
internal class StoredPairedDevices(
    private val kept: SecretText,
) : PairedDevices {
    private val lock = Mutex()
    private val known = MutableStateFlow<KnownDto?>(null)

    override suspend fun me(): DeviceId = DeviceId(known().me)

    override fun devices(): Flow<List<PairedDevice>> =
        flow {
            known()
            emitAll(known.map { dto -> dto?.devices.orEmpty().map { it.toDevice() } })
        }

    override suspend fun save(device: PairedDevice): Unit =
        change { devices -> devices.filter { it.id != device.id.value } + DeviceDto(device) }

    override suspend fun remove(id: DeviceId): Unit = change { devices -> devices.filter { it.id != id.value } }

    private suspend fun change(edit: (List<DeviceDto>) -> List<DeviceDto>) =
        lock.withLock {
            val before = load()
            keep(KnownDto(before.me, edit(before.devices)))
        }

    private suspend fun known(): KnownDto = known.value ?: lock.withLock { load() }

    private suspend fun load(): KnownDto {
        known.value?.let { return it }
        val stored = kept.read()?.let(::read)
        if (stored != null) return stored.also { known.value = it }
        return KnownDto(newId(), emptyList()).also { known.value = it }
    }

    private suspend fun keep(dto: KnownDto) {
        kept.write(Json.encodeToString(dto))
        known.value = dto
    }

    private fun read(text: String): KnownDto? =
        try {
            json.decodeFromString<KnownDto>(text)
        } catch (_: IllegalArgumentException) {
            null
        }

    @OptIn(ExperimentalUuidApi::class)
    private fun newId() = Uuid.random().toHexString()

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
private class KnownDto(
    val me: String,
    val devices: List<DeviceDto>,
)

@Serializable
private class DeviceDto(
    val id: String,
    val name: String,
    val key: String,
) {
    constructor(device: PairedDevice) : this(device.id.value, device.name, device.key.base64)

    fun toDevice() = PairedDevice(DeviceId(id), name, DeviceKey(key))
}
