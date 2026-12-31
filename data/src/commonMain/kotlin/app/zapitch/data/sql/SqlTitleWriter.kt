package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.SearchText
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.TitleWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

public class SqlTitleWriter(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : TitleWriter {
    private val queries = db.titleQueries

    override suspend fun loadedAt(
        source: SourceId,
        kind: TitleKind,
        categoryId: String?,
    ): Long =
        withContext(ioDispatcher) {
            val query =
                if (categoryId == null) {
                    queries.listLoadedAt(source.value, kind.name)
                } else {
                    queries.categoryLoadedAt(source.value, kind.name, categoryId)
                }
            query.executeAsOneOrNull() ?: 0
        }

    override suspend fun replaceCategories(
        source: SourceId,
        kind: TitleKind,
        categories: List<CatalogCategory>,
        atEpochMillis: Long,
    ): Unit =
        withContext(ioDispatcher) {
            db.writingFor(source) {
                val kept = categories.map { it.id }.toSet()
                queries.categoryIds(source.value, kind.name).executeAsList().filter { it !in kept }.forEach {
                    queries.deleteMembersOfCategory(source.value, kind.name, it)
                    queries.deleteCategory(source.value, kind.name, it)
                }
                categories.forEachIndexed { index, it ->
                    val position = index.toLong()
                    queries.addCategory(source.value, kind.name, it.id, it.name, it.group, position)
                    queries.updateCategory(it.name, it.group, position, source.value, kind.name, it.id)
                }
                queries.addList(source.value, kind.name)
                queries.setListLoaded(atEpochMillis, source.value, kind.name)
            }
        }

    private val genreSets = GenreSets()

    override suspend fun replaceTitles(
        category: TitleCategoryKey,
        titles: List<CatalogTitle>,
        atEpochMillis: Long,
        datedAfterMillis: Long,
    ): Unit =
        withContext(ioDispatcher) {
            val (source, kind, id) = category
            db.writingFor(source) {
                val genres = genreSets.batch()
                afterCommit { genreSets.remember(genres) }
                queries.deleteMembersOfCategory(source.value, kind.name, id)
                titles.forEachIndexed { index, title ->
                    insert(source, kind, title, genres, datedAfterMillis)
                    queries.insertMember(source.value, kind.name, id, title.id, index.toLong())
                }
                queries.setCategoryLoaded(atEpochMillis, source.value, kind.name, id)
            }
        }

    override fun addTitles(
        source: SourceId,
        kind: TitleKind,
        titles: List<CatalogTitle>,
        datedAfterMillis: Long,
    ) {
        db.writingFor(source) {
            val genres = genreSets.batch()
            afterCommit { genreSets.remember(genres) }
            titles.forEach { title ->
                insert(source, kind, title, genres, datedAfterMillis)
                // The provider lists newest first, and higher ids are newer.
                title.categoryIds.forEach { queries.insertMember(source.value, kind.name, it, title.id, -title.id) }
            }
        }
    }

    override suspend fun setGenre(
        key: TitleKey,
        genre: String,
    ): Unit =
        withContext(ioDispatcher) {
            queries.transaction {
                val genres = genreSets.batch()
                afterCommit { genreSets.remember(genres) }
                genres.idOf(genre)?.let { queries.setGenreSet(it, key.source.value, key.kind.name, key.id) }
            }
        }

    override suspend fun setPicture(
        key: TitleKey,
        url: String,
    ) {
        withContext(ioDispatcher) { queries.setPicture(key.source.value, key.kind.name, key.id, url) }
    }

    override suspend fun markComplete(
        source: SourceId,
        kind: TitleKind,
        atEpochMillis: Long,
    ): Unit =
        withContext(ioDispatcher) {
            db.writingFor(source) {
                queries.setAllCategoriesLoaded(atEpochMillis, source.value, kind.name)
                queries.setListComplete(atEpochMillis, source.value, kind.name)
            }
        }

    private fun insert(
        source: SourceId,
        kind: TitleKind,
        title: CatalogTitle,
        genres: GenreSets.Batch,
        datedAfterMillis: Long,
    ) = queries
        .insertTitle(
            sourceId = source.value,
            kind = kind.name,
            id = title.id,
            name = title.name,
            posterUrl = title.posterUrl,
            year = title.year?.toLong(),
            rating = title.rating,
            quality = title.quality,
            extension = title.extension,
            genreSet = title.genre?.let(genres::idOf),
            addedAt = title.addedAtMillis?.takeIf { it > datedAfterMillis },
            searched = SearchText.of(title.name),
        )

    /**
     * Stores each genre text once. Providers repeat a few hundred texts across all their titles, so each is read and
     * written once while the app runs, and a title costs a lookup. Genre sets are never deleted, so what this remembers
     * stays true once its transaction commits.
     */
    private inner class GenreSets {
        // Replaced whole rather than changed, so writers on other threads need no lock; a race only reads a text again.
        @Volatile
        private var written: Map<String, Long?> = emptyMap()

        fun batch() = Batch(written)

        fun remember(batch: Batch) {
            if (batch.added.isEmpty()) return
            val all = written + batch.added
            written = if (all.size > MAX_TEXTS) batch.added.toMap() else all
        }

        /** One transaction's genre sets: those already written, and those it adds. */
        inner class Batch(
            private val known: Map<String, Long?>,
        ) {
            val added = HashMap<String, Long?>()

            fun idOf(text: String): Long? =
                if (text in known) {
                    known[text]
                } else {
                    added.getOrPut(text) {
                        GenreText.of(text)?.let { genres ->
                            GenreText.idOf(genres).also { queries.addGenreSet(it, genres) }
                        }
                    }
                }
        }
    }

    private companion object {
        // Far more than a provider has, so the memory stays a few hundred kilobytes at most.
        const val MAX_TEXTS = 4096
    }
}
