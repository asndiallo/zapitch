package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.Schedule
import app.zapitch.domain.model.GuideKey
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.GuideReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

public class SqlGuideReader(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : GuideReader {
    private val queries = db.guideQueries

    /** Follows the small table, not the programmes, which change hundreds of times while a guide loads. */
    override fun changes(): Flow<Unit> =
        queries
            .guides()
            .asFlow()
            .mapToList(ioDispatcher)
            .distinctUntilChanged()
            .map {}

    override suspend fun programmes(
        channels: Set<GuideKey>,
        fromMillis: Long,
        toMillis: Long,
    ): Map<GuideKey, List<Programme>> =
        withContext(ioDispatcher) {
            channels
                .groupBy({ it.source }, { it.id })
                .flatMap { (source, ids) -> ids.chunked(MAX_SQL_VARIABLES).map { source to it } }
                .flatMap { (source, ids) -> read(source, ids, fromMillis, toMillis) }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, all) -> Schedule.tidy(all).filter { it.endMillis > fromMillis } }
                .filterValues { it.isNotEmpty() }
        }

    override suspend fun groups(
        fromMillis: Long,
        toMillis: Long,
    ): List<String> =
        withContext(ioDispatcher) {
            queries.groupsWithGuide(profile.value, fromMillis, toMillis).executeAsList().distinct()
        }

    override suspend fun covered(
        fromMillis: Long,
        toMillis: Long,
    ): Set<GuideKey> =
        withContext(ioDispatcher) {
            queries
                .covered(profile.value, fromMillis, toMillis) { source, id -> GuideKey(SourceId(source), id) }
                .executeAsList()
                .toSet()
        }

    private fun read(
        source: SourceId,
        ids: List<String>,
        fromMillis: Long,
        toMillis: Long,
    ): List<Pair<GuideKey, Programme>> =
        queries
            .programmes(source.value, ids, fromMillis, toMillis) { id, start, end, title, description ->
                GuideKey(source, id) to Programme(title, description, start, end)
            }.executeAsList()

    private companion object {
        /** SQLite allows 999 in the versions some TVs have. */
        const val MAX_SQL_VARIABLES = 500
    }
}
