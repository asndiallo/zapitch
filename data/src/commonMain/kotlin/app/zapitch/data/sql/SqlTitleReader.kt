package app.zapitch.data.sql

import app.cash.sqldelight.Query
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.NearName
import app.zapitch.domain.catalog.SearchText
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategory
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.TitleReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

public class SqlTitleReader(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : TitleReader {
    private val queries = db.titleQueries
    private val near = NearTitles(db, profile)

    override fun categories(kind: TitleKind): Flow<List<TitleCategory>> =
        queries
            .categories(profile.value, kind.name) { source, id, name, group ->
                TitleCategory(TitleCategoryKey(SourceId(source), kind, id), name, group)
            }.asList()

    override fun titles(category: TitleCategoryKey): Flow<List<Title>> =
        queries.titlesInCategory(category.source.value, category.kind.name, category.id, ::titleOf).asList()

    override suspend fun first(
        category: TitleCategoryKey,
        max: Int,
    ): List<Title> =
        withContext(ioDispatcher) {
            queries
                .firstInCategory(category.source.value, category.kind.name, category.id, max.toLong(), ::titleOf)
                .executeAsList()
        }

    override fun search(
        text: String,
        kinds: Set<TitleKind>,
    ): Flow<List<Title>> {
        val searched = SearchText.of(text)
        if (searched.isEmpty()) return flowOf(emptyList())
        return queries
            .searchTitles(profile.value, kinds.map { it.name }, LikePattern.of(searched), SEARCH_LIMIT, ::titleOf)
            .asFlow()
            .map { query ->
                withContext(ioDispatcher) {
                    val found = query.executeAsList()
                    if (found.size >= FEW) found else (found + near.find(searched, kinds)).distinctBy { it.key }
                }
            }
    }

    override fun search(
        text: String,
        category: TitleCategoryKey,
    ): Flow<List<Title>> {
        val searched = SearchText.of(text)
        if (searched.isEmpty()) return flowOf(emptyList())
        return queries
            .searchedInCategory(category.source.value, category.kind.name, category.id, ::Searched)
            .asFlow()
            .map { query -> withContext(ioDispatcher) { inCategory(query.executeAsList(), searched) } }
    }

    /** Those with every word, in any order and as the category has them, then, when they're few, those nearly the same. */
    private fun inCategory(
        titles: List<Searched>,
        searched: String,
    ): List<Title> {
        val words = LikePattern.words(searched)
        val (found, others) = titles.partition { title -> words.all { it in title.searched } }
        val name = if (found.size < FEW) NearName.of(searched) else null
        val nearly =
            name?.let { near ->
                others
                    .mapNotNull { title -> near.mistakesIn(title.searched)?.let { it to title } }
                    .sortedBy { it.first }
                    .map { it.second }
            }
        return (found + nearly.orEmpty()).map { it.title }
    }

    override suspend fun find(key: TitleKey): Title? =
        withContext(ioDispatcher) {
            queries.findTitle(key.source.value, key.kind.name, key.id, ::titleOf).executeAsOneOrNull()
        }

    override fun isComplete(kind: TitleKind): Flow<Boolean> =
        queries
            .incompleteLists(profile.value, kind.name)
            .asFlow()
            .mapToOne(ioDispatcher)
            .map { it == 0L }

    override fun newest(max: Int): Flow<List<Title>> =
        queries.newestTitles(profile.value, max.toLong(), ::titleOf).asList()

    override suspend fun newestIn(
        kind: TitleKind,
        group: String,
        max: Int,
    ): List<Title> =
        withContext(ioDispatcher) {
            queries.newestInGroup(kind.name, profile.value, group, max.toLong(), ::titleOf).executeAsList()
        }

    private fun <T : Any> Query<T>.asList(): Flow<List<T>> = asFlow().mapToList(ioDispatcher)

    /** Matches the columns of searchedInCategory. */
    private class Searched(
        val searched: String,
        val title: Title,
    ) {
        constructor(
            searched: String,
            sourceId: Long,
            kind: String,
            id: Long,
            name: String,
            posterUrl: String?,
            year: Long?,
            rating: Double?,
            quality: String,
            extension: String,
        ) : this(searched, titleOf(sourceId, kind, id, name, posterUrl, year, rating, quality, extension))
    }

    private companion object {
        const val SEARCH_LIMIT = 100L

        /** Fewer than this may mean a word was mistyped, here or by the provider. */
        const val FEW = 5
    }
}
