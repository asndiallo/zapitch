package app.zapitch.domain.usecase

import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.address
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.CatalogSource
import app.zapitch.domain.port.SourceStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Renames a source, or follows its provider to another address with everything saved about it kept. */
public class EditSource(
    private val provider: CatalogSource,
    private val sources: SourceStore,
    private val vault: AccountVault,
    private val refresh: RefreshSource,
) {
    /** Null when the login can't be read, so there's no address to change. */
    public suspend fun addressOf(source: SourceId): String? = vault.load(source)?.address

    public suspend fun rename(
        source: SourceId,
        name: String,
    ): Unit = sources.rename(source, name)

    /** Works at the new address or changes nothing. */
    public suspend fun move(
        source: SourceId,
        address: String,
    ) {
        val account = vault.load(source) ?: throw ProviderException.InvalidLogin()
        if (address.trim() == account.address) return
        val moved = provider.relocate(account, address)
        refresh(source, moved)
        withContext(NonCancellable) { vault.save(source, moved) }
    }
}
