package app.zapitch.domain.usecase

import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.SourceStore
import kotlinx.coroutines.flow.first

/** Channels of several sources. One failing source doesn't stop the others. */
public class RefreshSources(
    private val sources: SourceStore,
    private val refresh: RefreshSource,
    private val clock: Clock,
) {
    /** Those that are out of date. Event channels are renamed all day, so old lists mislead. */
    public suspend fun due(wanted: Set<SourceId>): Set<SourceId> {
        val oldest = clock.epochMillis() - MAX_AGE_MILLIS
        return sources
            .sources()
            .first()
            .filter { it.id in wanted && it.refreshedAtEpochMillis < oldest }
            .map { it.id }
            .toSet()
    }

    public suspend fun stale(wanted: Set<SourceId>): Unit = all(due(wanted))

    public suspend fun all(wanted: Set<SourceId>) {
        var failure: ProviderException? = null
        for (source in wanted) {
            try {
                refresh(source)
            } catch (e: ProviderException) {
                failure = e
            }
        }
        failure?.let { throw it }
    }

    private companion object {
        const val MAX_AGE_MILLIS = 6L * 60 * 60 * 1000
    }
}
