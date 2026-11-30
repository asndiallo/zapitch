package app.zapitch.domain.usecase

import app.zapitch.domain.catalog.GuideIds
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.GuideSource
import app.zapitch.domain.port.GuideWriter

/** Downloads guides, keeping only what can be shown: channels the user has, from now on. */
public class RefreshGuide(
    private val provider: GuideSource,
    private val writer: GuideWriter,
    private val vault: AccountVault,
    private val clock: Clock,
    private val work: LargeWork = LargeWork(),
) {
    /** Those that are out of date. One failing source doesn't stop the others. */
    public suspend fun stale(sources: Set<SourceId>): Unit =
        refresh(sources) { writer.loadedAt(it) < clock.epochMillis() - MAX_AGE_MILLIS }

    public suspend fun all(sources: Set<SourceId>): Unit = refresh(sources) { true }

    private suspend fun refresh(
        sources: Set<SourceId>,
        isDue: suspend (SourceId) -> Boolean,
    ) {
        var failure: ProviderException? = null
        work.run {
            for (source in sources) {
                try {
                    if (isDue(source)) refresh(source)
                } catch (e: ProviderException) {
                    failure = e
                }
            }
        }
        failure?.let { throw it }
    }

    private suspend fun refresh(source: SourceId) {
        val account = vault.load(source) ?: throw ProviderException.InvalidLogin()
        val wanted = writer.wantedIds(source)
        val from = clock.epochMillis() - KEPT_PAST_MILLIS
        val to = clock.epochMillis() + KEPT_AHEAD_MILLIS
        writer.begin(source)
        provider.guide(account) { batch ->
            val kept = batch.mapNotNull { clean(it, wanted, from, to) }
            if (kept.isNotEmpty()) writer.add(source, kept)
        }
        writer.finish(source, clock.epochMillis())
    }

    /** Guides contain programmes that end before they start, or last for days. */
    private fun clean(
        item: CatalogProgramme,
        wanted: Set<String>,
        from: Long,
        to: Long,
    ): CatalogProgramme? {
        val id = GuideIds.normalize(item.guideId)?.takeIf { it in wanted } ?: return null
        val (title, _, start, end) = item.programme
        if (title.isBlank() || end <= start || end - start > MAX_LENGTH_MILLIS) return null
        return if (end <= from || start >= to) null else item.copy(guideId = id)
    }

    private companion object {
        const val HOUR_MILLIS = 60L * 60 * 1000
        const val MAX_AGE_MILLIS = 12 * HOUR_MILLIS
        const val KEPT_PAST_MILLIS = 3 * HOUR_MILLIS
        const val KEPT_AHEAD_MILLIS = 72 * HOUR_MILLIS
        const val MAX_LENGTH_MILLIS = 24 * HOUR_MILLIS
    }
}
