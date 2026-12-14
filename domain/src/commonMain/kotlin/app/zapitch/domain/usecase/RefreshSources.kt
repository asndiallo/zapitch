package app.zapitch.domain.usecase

import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.SourceStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Channels of several sources. One failing source doesn't stop the others. */
public class RefreshSources(
    private val sources: SourceStore,
    private val refresh: RefreshSource,
    private val clock: Clock,
) {
    private val turn = Mutex()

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

    /** One caller after the other, so that the second finds what the first has just loaded. */
    public suspend fun stale(wanted: Set<SourceId>): Unit = turn.withLock { all(due(wanted)) }

    /**
     * Those still without their channels, each time that changes: another device can bring a source here, or give one a
     * new login.
     */
    public fun unloaded(wanted: Set<SourceId>): Flow<Set<SourceId>> =
        sources
            .sources()
            .map { all -> all.filter { it.id in wanted && it.refreshedAtEpochMillis == 0L }.map { it.id }.toSet() }
            .distinctUntilChanged()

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
