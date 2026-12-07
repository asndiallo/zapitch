package app.zapitch.core

import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Keeps logins in the Keychain. */
public class KeychainAccountVault internal constructor(
    private val keychain: KeychainText,
    private val io: CoroutineDispatcher,
) : AccountVault {
    public constructor(io: CoroutineDispatcher) : this(KeychainText(SERVICE), io)

    override suspend fun load(source: SourceId): ProviderAccount? =
        withContext(io) { keychain.read(source.key)?.let(StoredText::account) }

    override suspend fun save(
        source: SourceId,
        account: ProviderAccount,
    ): Unit = withContext(io) { keychain.write(source.key, StoredText.of(account)) }

    override suspend fun remove(source: SourceId): Unit = withContext(io) { keychain.delete(source.key) }

    internal companion object {
        const val SERVICE = "app.zapitch.account"
    }
}

internal val SourceId.key: String
    get() = "source-$value"
