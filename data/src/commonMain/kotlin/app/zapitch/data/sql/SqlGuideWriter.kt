package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.GuideWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Writes in short transactions, because one long one would keep everything else from saving meanwhile. */
public class SqlGuideWriter(
    db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : GuideWriter {
    private val queries = db.guideQueries

    override suspend fun loadedAt(source: SourceId): Long =
        withContext(ioDispatcher) { queries.loadedAt(source.value).executeAsOneOrNull() ?: 0 }

    override suspend fun wantedIds(source: SourceId): Set<String> =
        withContext(ioDispatcher) {
            queries
                .wantedIds(source.value)
                .executeAsList()
                .toSet()
        }

    override suspend fun begin(source: SourceId) {
        withContext(ioDispatcher) { queries.deleteOtherVersions(source.value, currentVersion(source)) }
    }

    override fun add(
        source: SourceId,
        programmes: List<CatalogProgramme>,
    ) {
        queries.transaction {
            val version = currentVersion(source) + 1
            programmes.forEach { (guideId, it) ->
                queries.addProgramme(
                    sourceId = source.value,
                    version = version,
                    guideId = guideId,
                    startAt = it.startMillis,
                    endAt = it.endMillis,
                    title = it.title,
                    description = it.description,
                )
            }
        }
    }

    override suspend fun finish(
        source: SourceId,
        atEpochMillis: Long,
    ) {
        withContext(ioDispatcher) {
            val version = currentVersion(source) + 1
            queries.setGuide(source.value, version, atEpochMillis)
            queries.deleteOtherVersions(source.value, version)
        }
    }

    private fun currentVersion(source: SourceId): Long = queries.version(source.value).executeAsOneOrNull() ?: 0
}
