package app.zapitch.domain.usecase

import app.zapitch.domain.catalog.VariantClassifier
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.CatalogSource
import app.zapitch.domain.port.CatalogWriter
import app.zapitch.domain.port.Clock
import app.zapitch.domain.sports.EventFinder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

public class RefreshSource(
    private val provider: CatalogSource,
    private val writer: CatalogWriter,
    private val vault: AccountVault,
    private val clock: Clock,
    private val work: LargeWork = LargeWork(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    public suspend operator fun invoke(source: SourceId) {
        val account = vault.load(source) ?: throw ProviderException.InvalidLogin()
        work.run { whileItChanges(account, { vault.load(source) }) { invoke(source, it) } }
    }

    /**
     * Downloads everything before writing, so a failed refresh keeps the previous channels. Doesn't wait for other work,
     * because someone signing in is waiting for this.
     */
    internal suspend operator fun invoke(
        source: SourceId,
        account: ProviderAccount,
    ) {
        val channels = ArrayList<CatalogChannel>()
        val categories = provider.load(account) { batch -> channels.addAll(batch) }
        val loadedAt = clock.epochMillis()
        // Seconds of work on a large list: on the caller's thread, which answers the remote, the app would stop
        // responding and be closed, then start the same refresh again.
        withContext(computeDispatcher) {
            val variants = VariantClassifier(categories)
            val events = EventFinder(categories, loadedAt)
            writer.replace(source, categories, channels.map { events.annotate(variants.classify(it)) }, loadedAt)
        }
    }
}
