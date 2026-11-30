package app.zapitch.domain.port

import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import kotlin.coroutines.cancellation.CancellationException

/** Reads live channels from a provider. */
public interface CatalogSource {
    /** Checks [account] and returns it with details such as the URL scheme resolved. */
    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun authenticate(account: ProviderAccount): ProviderAccount

    /**
     * Checks the same login at another address. Keeps the kind of account, because another kind numbers channels
     * differently and would lose what's saved about them.
     */
    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun relocate(
        account: ProviderAccount,
        address: String,
    ): ProviderAccount

    /**
     * Delivers channels in batches so the raw response is never held in memory at once. Categories come last because
     * a playlist only reveals them along the way.
     */
    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun load(
        account: ProviderAccount,
        onBatch: (List<CatalogChannel>) -> Unit,
    ): List<CatalogCategory>
}
