package app.zapitch.domain.usecase

import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.OnDemandSource
import app.zapitch.domain.port.TitleWriter

/** Loads movies and shows as they're asked for, since everything at once would be far too much. */
public class LoadTitles(
    private val provider: OnDemandSource,
    private val writer: TitleWriter,
    private val vault: AccountVault,
    private val clock: Clock,
    private val work: LargeWork = LargeWork(),
) {
    /** The categories of every one of [sources], unless loaded recently. One failing source doesn't stop the others. */
    public suspend fun categories(
        sources: Set<SourceId>,
        kind: TitleKind,
    ) {
        var failure: ProviderException? = null
        for (source in sources) {
            if (isFresh(source, kind, categoryId = null)) continue
            try {
                val categories = provider.titleCategories(account(source), kind)
                writer.replaceCategories(source, kind, categories, clock.epochMillis())
            } catch (e: ProviderException) {
                failure = e
            }
        }
        failure?.let { throw it }
    }

    public suspend fun category(category: TitleCategoryKey) {
        if (isFresh(category.source, category.kind, category.id)) return
        val titles = ArrayList<CatalogTitle>()
        provider.titles(account(category.source), category.kind, category.id) { titles.addAll(it) }
        val now = clock.epochMillis()
        writer.replaceTitles(category, titles, now, datedAfterMillis = now - RECENT_MILLIS)
    }

    /** Everything of a kind, so all of it can be searched. Takes minutes. */
    public suspend fun everything(
        sources: Set<SourceId>,
        kind: TitleKind,
    ): Unit =
        work.run {
            for (source in sources) {
                val account = account(source)
                val categories = provider.titleCategories(account, kind)
                if (categories.isEmpty()) continue
                val now = clock.epochMillis()
                writer.replaceCategories(source, kind, categories, now)
                provider.titles(account, kind, categoryId = null) {
                    writer.addTitles(source, kind, it, datedAfterMillis = now - RECENT_MILLIS)
                }
                writer.markComplete(source, kind, now)
            }
        }

    private suspend fun isFresh(
        source: SourceId,
        kind: TitleKind,
        categoryId: String?,
    ): Boolean = writer.loadedAt(source, kind, categoryId) > clock.epochMillis() - MAX_AGE_MILLIS

    private suspend fun account(source: SourceId): ProviderAccount =
        vault.load(source) ?: throw ProviderException.InvalidLogin()

    private companion object {
        const val MAX_AGE_MILLIS = 24L * 60 * 60 * 1000

        // What Recently added reaches back to. On a large provider that's a few percent of titles, which keeps the
        // index of dates small.
        const val RECENT_MILLIS = 90 * MAX_AGE_MILLIS
    }
}
