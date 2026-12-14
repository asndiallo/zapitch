package app.zapitch.core

import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.PinHasher
import app.zapitch.domain.port.PlaybackSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class MemoryVault : AccountVault {
    val accounts = mutableMapOf<SourceId, ProviderAccount>()

    /** As a Keychain does when an item was saved by another build. */
    var refusesRemoving: SourceId? = null

    override suspend fun load(source: SourceId) = accounts[source]

    override suspend fun save(
        source: SourceId,
        account: ProviderAccount,
    ) {
        accounts[source] = account
    }

    override suspend fun remove(source: SourceId) {
        check(source != refusesRemoving) { "Refused" }
        accounts -= source
    }
}

internal class MemoryAddresses : GuideAddresses {
    private val addresses = mutableMapOf<SourceId, List<String>>()

    override suspend fun of(source: SourceId) = addresses[source].orEmpty()

    override suspend fun save(
        source: SourceId,
        addresses: List<String>,
    ) {
        this.addresses[source] = addresses
    }

    override suspend fun remove(source: SourceId) {
        addresses -= source
    }
}

internal class MemorySecret : SecretText {
    var text: String? = null

    override suspend fun read() = text

    override suspend fun write(text: String) {
        this.text = text
    }
}

internal class FixedSettings : PlaybackSettingsStore {
    override val settings = MutableStateFlow(PlaybackSettings())

    override fun update(settings: PlaybackSettings) {
        this.settings.value = settings
    }
}

internal class PlainHasher : PinHasher {
    override fun newSalt() = ByteArray(16)

    override fun hash(
        pin: String,
        salt: ByteArray,
    ) = pin.encodeToByteArray()
}
