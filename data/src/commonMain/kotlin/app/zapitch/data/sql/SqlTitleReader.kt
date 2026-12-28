package app.zapitch.data.sql

import app.cash.sqldelight.Query
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import app.zapitch.data.db.ZapitchDatabase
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
    ): Flow<List<Title>> =
        if (text.isBlank()) {
            flowOf(emptyList())
        } else {
            queries
                .searchTitles(
                    profile.value,
                    kinds.map { it.name },
                    LikePattern.of(text),
                    SEARCH_LIMIT,
                    ::titleOf,
                ).asList()
        }

    override suspend fun find(key: TitleKey): Title? =
        withContext(ioDispatcher) {
            queries.findTitle(key.source.value, key.kind.name, key.id, ::titleOf).executeAsOneOrNull()
        }

    override suspend fun sameGenre(
        key: TitleKey,
        max: Int,
    ): List<Title> =
        withContext(ioDispatcher) {
            val stored = queries.genresOf(key.source.value, key.kind.name, key.id).executeAsOneOrNull()
            // The first genres a provider names are the main ones.
            val genres = stored?.let(GenreText::genres).orEmpty().take(MATCHED_GENRES)
            if (genres.isEmpty()) return@withContext emptyList()
            val patterns = genres.map(LikePattern::genre) + List(MATCHED_GENRES - genres.size) { "" }
            queries
                .sameGenre(
                    profile.value,
                    key.kind.name,
                    key.source.value,
                    key.id,
                    patterns[0],
                    patterns[1],
                    patterns[2],
                    max.toLong(),
                    ::titleOf,
                ).executeAsList()
        }

    override suspend fun sameCategory(
        key: TitleKey,
        max: Int,
    ): List<Title> =
        withContext(ioDispatcher) {
            queries
                .sameCategory(profile.value, key.source.value, key.kind.name, key.id, max.toLong(), ::titleOf)
                .executeAsList()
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

    private companion object {
        const val SEARCH_LIMIT = 100L
        const val MATCHED_GENRES = 3
    }
}
