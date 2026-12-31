package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.Likeness
import app.zapitch.domain.catalog.Themes
import app.zapitch.domain.catalog.Topic
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.TopicSearch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

public class SqlTopicSearch(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
) : TopicSearch {
    private class Category(
        val key: TitleCategoryKey,
        val name: Topic.CategoryName,
    )

    /** Which of a topic's genres a title has itself, a bit for each. */
    private class OwnGenres(
        val genres: Int,
        val year: Int?,
    )

    private class Ranked(
        val key: TitleKey,
        val score: Float,
    )

    private val queries = db.titleQueries

    override suspend fun find(
        topic: Topic,
        kinds: Set<TitleKind>,
        category: TitleCategoryKey?,
        max: Int,
    ): List<Title> =
        withContext(ioDispatcher) {
            val sets = setsOf(topic.genres)
            kinds
                .flatMap(::categories)
                .groupBy { it.key.source to it.key.kind }
                .filterKeys { category == null || it == category.source to category.kind }
                .flatMap { (list, categories) ->
                    ranked(list.first, list.second, fitting(topic, sets, categories, category))
                }.sortedByDescending { it.score }
                .asSequence()
                .mapNotNull(::visible)
                .take(max)
                .toList()
        }

    private fun categories(kind: TitleKind): List<Category> =
        queries
            .categories(profile.value, kind.name) { source, id, name, _ ->
                Category(TitleCategoryKey(SourceId(source), kind, id), Topic.CategoryName(name))
            }.executeAsList()

    /** The years of the titles of one list that fit all of [topic], by id. Each part looks only among those left. */
    private fun CoroutineScope.fitting(
        topic: Topic,
        sets: Map<Long, Int>,
        categories: List<Category>,
        within: TitleCategoryKey?,
    ): Map<Long, Int?> {
        var left = within?.let { membersOf(listOf(it), null) }
        // Words first: fewer lists are Turkish than drama.
        for (word in topic.words) {
            left = membersOf(categories.filter { it.name.has(word) }.map { it.key }, left)
            if (left.isEmpty()) return left
        }
        if (topic.genres.isEmpty()) return left.orEmpty()
        val own = ofGenres(sets, categories.first().key, left)
        topic.genres.forEachIndexed { index, genre ->
            val fits = membersOf(categories.filter { it.name.isAbout(genre) }.map { it.key }, left)
            for ((title, found) in own) {
                if (found.genres and (1 shl index) != 0 && left?.contains(title) != false) fits[title] = found.year
            }
            left = fits
        }
        return left.orEmpty()
    }

    private fun CoroutineScope.membersOf(
        categories: List<TitleCategoryKey>,
        among: Map<Long, Int?>?,
    ): MutableMap<Long, Int?> {
        val members = HashMap<Long, Int?>()
        for ((source, kind, id) in categories) {
            ensureActive()
            queries
                .membersOfCategory(source.value, kind.name, id) { title, year, _ ->
                    if (among == null || title in among) members[title] = year?.toInt()
                }.executeAsList()
        }
        return members
    }

    /** The sets with any of [genres], each a bit by its place there. */
    private fun setsOf(genres: List<Themes>): Map<Long, Int> {
        val sets = HashMap<Long, Int>()
        if (genres.isEmpty()) return sets
        queries
            .genreSets { id, text ->
                val themes = Themes.of(text)
                var found = 0
                genres.forEachIndexed { index, genre -> if (genre in themes) found = found or (1 shl index) }
                if (found != 0) sets[id] = found
            }.executeAsList()
        return sets
    }

    /** The titles of the list [of] is in whose own genres are in [sets]. Read once, however many genres are asked for. */
    private fun CoroutineScope.ofGenres(
        sets: Map<Long, Int>,
        of: TitleCategoryKey,
        among: Map<Long, Int?>?,
    ): Map<Long, OwnGenres> {
        ensureActive()
        val own = HashMap<Long, OwnGenres>()
        if (sets.isEmpty()) return own
        queries
            .titlesWithGenre(of.source.value, of.kind.name) { title, year, set ->
                val found = sets[set]
                if (found != null && (among == null || title in among)) own[title] = OwnGenres(found, year?.toInt())
            }.executeAsList()
        return own
    }

    /** The newest, those in many of the provider's lists first. */
    private fun CoroutineScope.ranked(
        source: SourceId,
        kind: TitleKind,
        years: Map<Long, Int?>,
    ): List<Ranked> {
        val now = FIRST_YEAR + (clock.epochMillis() / MILLIS_A_YEAR).toInt()
        val scores = years.mapValues { (_, year) -> Likeness.of(1f, now, year) }
        // Counting copies is the slow part.
        val likeliest = scores.entries.sortedByDescending { it.value }.take(COUNTED)
        return likeliest.chunked(MAX_BOUND).flatMap { some ->
            ensureActive()
            queries
                .copiesOfTitles(source.value, kind.name, some.map { it.key }) { id, copies ->
                    Ranked(TitleKey(source, kind, id), Likeness.copies(copies) * (scores[id] ?: 0f))
                }.executeAsList()
        }
    }

    private fun visible(found: Ranked): Title? {
        val (source, kind, id) = found.key
        return queries.findVisible(source.value, kind.name, id, profile.value, ::titleOf).executeAsOneOrNull()
    }

    private companion object {
        const val COUNTED = 1_000

        /** What older SQLite takes in one statement is 999. */
        const val MAX_BOUND = 500
        const val FIRST_YEAR = 1970
        const val MILLIS_A_YEAR = 31_556_952_000L
    }
}
