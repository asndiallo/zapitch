package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.Schedule
import app.zapitch.domain.model.GuideKey
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.ProgrammeReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Programmes of any profile's channels, since the keys say which source they're from. */
public class SqlProgrammeReader(
    db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : ProgrammeReader {
    private val queries = db.guideQueries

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
