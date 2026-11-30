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

public class RefreshSource(
    private val provider: CatalogSource,
    private val writer: CatalogWriter,
    private val vault: AccountVault,
    private val clock: Clock,
    private val work: LargeWork = LargeWork(),
) {
    public suspend operator fun invoke(source: SourceId) {
        val account = vault.load(source) ?: throw ProviderException.InvalidLogin()
        work.run { invoke(source, account) }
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
        val variants = VariantClassifier(categories)
        val events = EventFinder(categories, loadedAt)
        writer.replace(source, categories, channels.map { events.annotate(variants.classify(it)) }, loadedAt)
    }
}
