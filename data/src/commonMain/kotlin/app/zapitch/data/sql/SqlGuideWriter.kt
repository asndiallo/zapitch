package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.FoldedText
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.GuideWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Writes in short transactions, because one long one would keep everything else from saving meanwhile. */
public class SqlGuideWriter(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : GuideWriter {
    private val queries = db.guideQueries

    override suspend fun loadedAt(source: SourceId): Long =
        withContext(ioDispatcher) { queries.loadedAt(source.value).executeAsOneOrNull() ?: 0 }

    override fun toLoad(): Flow<Set<SourceId>> =
        queries
            .toLoad()
            .asFlow()
            .mapToList(ioDispatcher)
            .map { ids -> ids.map(::SourceId).toSet() }
            .distinctUntilChanged()

    override suspend fun wantedIds(source: SourceId): Set<String> =
        withContext(ioDispatcher) {
            queries
                .wantedIds(source.value)
                .executeAsList()
                .toSet()
        }

    private val titles = RecentTitles()

    override suspend fun begin(source: SourceId) {
        titles.forget()
        withContext(ioDispatcher) { queries.deleteOtherVersions(source.value, currentVersion(source)) }
    }

    override fun add(
        source: SourceId,
        programmes: List<CatalogProgramme>,
    ) {
        db.writingFor(source) {
            val version = currentVersion(source) + 1
            val batch = titles.batch()
            afterCommit { titles.remember(batch) }
            programmes.forEach { (guideId, it) ->
                val titleId = batch.idOf(FoldedText.of(it.title))
                queries.addProgramme(
                    sourceId = source.value,
                    version = version,
                    guideId = guideId,
                    startAt = it.startMillis,
                    endAt = it.endMillis,
                    title = it.title,
                    titleId = titleId,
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
            db.writingFor(source) { queries.setGuide(source.value, version, atEpochMillis) }
            queries.deleteOtherVersions(source.value, version)
            queries.deleteUnusedProgrammeTitles()
            // Their ids may be gone now, and taken again by new titles.
            titles.forget()
        }
    }

    /**
     * The ids of titles this load wrote lately. A guide comes channel by channel and a channel repeats its own few
     * shows, so these few thousand find nearly every repeat; a title met again after it was forgotten gets a second
     * row, which search reads as well, until the guide next loads. Guides load one at a time, so this needs no lock.
     */
    private inner class RecentTitles {
        private val written = HashMap<String, Long>()

        fun batch() = Batch()

        fun remember(batch: Batch) {
            if (written.size + batch.added.size > MAX_TITLES) written.clear()
            written.putAll(batch.added)
        }

        fun forget() {
            written.clear()
        }

        /** One transaction's titles: it numbers those it adds after the last one written. */
        inner class Batch {
            val added = HashMap<String, Long>()
            private var last = queries.lastProgrammeTitle().executeAsOne()

            fun idOf(folded: String): Long =
                written[folded] ?: added.getOrPut(folded) {
                    (++last).also { queries.addProgrammeTitle(it, folded) }
                }
        }
    }

    private fun currentVersion(source: SourceId): Long = queries.version(source.value).executeAsOneOrNull() ?: 0

    private companion object {
        // A few hundred kilobytes at most.
        const val MAX_TITLES = 4096
    }
}
