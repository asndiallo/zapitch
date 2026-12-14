package app.zapitch.domain.usecase

import app.zapitch.domain.catalog.GuideIds
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.GuideSource
import app.zapitch.domain.port.GuideWriter
import app.zapitch.domain.port.XmltvSource
import kotlinx.coroutines.flow.Flow

/**
 * Downloads guides, keeping only what can be shown: channels the user has, from now on. A source's own guide comes
 * first; guides the user added fill in the channels it lacks, each channel from the first guide that has it, since two
 * guides' programmes don't line up.
 */
public class RefreshGuide(
    private val provider: GuideSource,
    private val writer: GuideWriter,
    private val vault: AccountVault,
    private val clock: Clock,
    private val addresses: GuideAddresses,
    private val xmltv: XmltvSource,
    private val work: LargeWork = LargeWork(),
) {
    /** Those that are out of date. One failing source doesn't stop the others. */
    public suspend fun stale(sources: Set<SourceId>): Unit = refresh(sources) { isDue(it) }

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

    /** Those that another device gave a new login or other addresses, each time that changes. */
    public fun toLoad(): Flow<Set<SourceId>> = writer.toLoad()

    /** Whether any is out of date. */
    public suspend fun isDue(sources: Set<SourceId>): Boolean = sources.any { isDue(it) }

    private suspend fun isDue(source: SourceId) = writer.loadedAt(source) < clock.epochMillis() - MAX_AGE_MILLIS

    private suspend fun refresh(source: SourceId) {
        suspend fun from() = vault.load(source)?.let { it to addresses.of(source) }
        whileItChanges(from() ?: throw ProviderException.InvalidLogin(), ::from) { (account, extras) ->
            refresh(source, account, extras)
        }
    }

    private suspend fun refresh(
        source: SourceId,
        account: ProviderAccount,
        extras: List<String>,
    ) {
        val wanted = writer.wantedIds(source)
        // Nothing could be kept, and it would count as loaded: perhaps the channels are still to come.
        if (wanted.isEmpty()) return
        val from = clock.epochMillis() - KEPT_PAST_MILLIS
        val to = clock.epochMillis() + KEPT_AHEAD_MILLIS
        val covered = HashSet<String>()

        suspend fun load(read: suspend ((List<CatalogProgramme>) -> Unit) -> Unit) {
            val found = HashSet<String>()
            read { batch ->
                val kept = batch.mapNotNull { clean(it, wanted, from, to)?.takeIf { item -> item.guideId !in covered } }
                kept.forEach { found += it.guideId }
                if (kept.isNotEmpty()) writer.add(source, kept)
            }
            covered += found
        }
        writer.begin(source)
        load { provider.guide(account, it) }
        // An added guide that fails, say a mistyped address, mustn't hold back the rest.
        var failure: ProviderException? = null
        for (address in extras) {
            try {
                load { xmltv.guide(address, it) }
            } catch (e: ProviderException) {
                failure = e
            }
        }
        // Unless nothing at all arrived, which would empty a guide that worked before.
        if (failure == null || covered.isNotEmpty()) writer.finish(source, clock.epochMillis())
        failure?.let { throw it }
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

    public companion object {
        private const val HOUR_MILLIS = 60L * 60 * 1000
        private const val MAX_AGE_MILLIS = 12 * HOUR_MILLIS
        private const val KEPT_PAST_MILLIS = 3 * HOUR_MILLIS

        /** How far ahead a guide is kept, so how far ahead it can be shown. */
        public const val KEPT_AHEAD_MILLIS: Long = 72 * HOUR_MILLIS
        private const val MAX_LENGTH_MILLIS = 24 * HOUR_MILLIS
    }
}
