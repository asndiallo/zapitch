package app.zapitch.core

import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.GuideAddresses
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** In the Keychain like logins, since a guide's address can carry a personal key. */
public class KeychainGuideAddresses internal constructor(
    private val keychain: KeychainText,
    private val io: CoroutineDispatcher,
) : GuideAddresses {
    public constructor(io: CoroutineDispatcher) : this(KeychainText(SERVICE), io)

    override suspend fun of(source: SourceId): List<String> =
        withContext(io) { keychain.read(source.key)?.let(StoredText::addresses).orEmpty() }

    override suspend fun save(
        source: SourceId,
        addresses: List<String>,
    ): Unit =
        withContext(io) {
            if (addresses.isEmpty()) {
                keychain.delete(
                    source.key,
                )
            } else {
                keychain.write(source.key, StoredText.of(addresses))
            }
        }

    override suspend fun remove(source: SourceId): Unit = withContext(io) { keychain.delete(source.key) }

    internal companion object {
        const val SERVICE = "app.zapitch.guides"
    }
}
