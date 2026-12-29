package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.catalog.Likeness
import app.zapitch.domain.catalog.Themes
import app.zapitch.domain.catalog.TitleName
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.port.SimilarTitles
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

public class SqlSimilarTitles(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : SimilarTitles {
    private class Place(
        val name: String,
        val group: String,
    )

    private val queries = db.titleQueries

    override suspend fun groupOf(key: TitleKey): String? =
        withContext(ioDispatcher) { places(key).firstOrNull()?.group }

    override suspend fun sameSeries(title: Title): List<Title> =
        withContext(ioDispatcher) {
            val (source, kind, id) = title.key
            val series = TitleName.series(title.name) ?: return@withContext emptyList()
            val group = places(title.key).firstOrNull()?.group ?: return@withContext emptyList()
            queries
                .namedInGroup(LikePattern.startingWith(series.start), source.value, kind.name, group, ::titleOf)
                .executeAsList()
                .filter { it.key.id != id && it.name in series }
        }

    override suspend fun sameThemes(
        key: TitleKey,
        max: Int,
    ): List<Title> =
        withContext(ioDispatcher) {
            val (source, kind, id) = key
            val places = places(key)
            val group = places.firstOrNull()?.group ?: return@withContext emptyList()
            val genres = queries.genresOf(source.value, kind.name, id).executeAsOneOrNull()
            val wanted = places.fold(Themes.of(genres.orEmpty())) { all, place -> all + Themes.of(place.name) }
            if (wanted.isEmpty) return@withContext emptyList()

            val scores = scores(key, group, wanted)
            scores.remove(id)
            // Counting copies is the slow part, and can't lift a title from further down.
            val likeliest = scores.entries.sortedByDescending { it.value }.take(COUNTED)
            val ranked = ArrayList<Pair<Long, Float>>(likeliest.size)
            for (some in likeliest.chunked(MAX_BOUND)) {
                ensureActive()
                queries
                    .copiesOfTitles(source.value, kind.name, some.map { it.key }) { other, copies ->
                        ranked += other to Likeness.copies(copies) * (scores[other] ?: 0f)
                    }.executeAsList()
            }
            ranked
                .sortedByDescending { it.second }
                .take(max)
                .mapNotNull { (other, _) ->
                    queries.findTitle(source.value, kind.name, other, ::titleOf).executeAsOneOrNull()
                }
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

    /** How well each title of [group] fits, by id: by its own genres, or by its category's name when it has none. */
    private fun CoroutineScope.scores(
        key: TitleKey,
        group: String,
        wanted: Themes,
    ): MutableMap<Long, Float> {
        val (source, kind, id) = key
        val year = queries.findTitle(source.value, kind.name, id, ::titleOf).executeAsOneOrNull()?.year
        val overlaps = HashMap<Long, Float>()
        queries.genreSets { set, genres -> overlaps[set] = Themes.of(genres).overlap(wanted) }.executeAsList()
        val scores = HashMap<Long, Float>()
        for (category in queries.categoriesInGroup(source.value, kind.name, group).executeAsList()) {
            ensureActive()
            val inCategory = Themes.of(category.name).overlap(wanted)
            queries
                .membersOfCategory(source.value, kind.name, category.id) { other, otherYear, genreSet ->
                    val byGenre = genreSet?.let(overlaps::get)
                    val overlap = byGenre?.let { if (it < Likeness.MIN_GENRE_OVERLAP) 0f else it } ?: inCategory
                    val score = Likeness.of(overlap, year, otherYear?.toInt())
                    if (score > (scores[other] ?: 0f)) scores[other] = score
                }.executeAsList()
        }
        return scores
    }

    private fun places(key: TitleKey): List<Place> =
        queries.categoriesOfTitle(profile.value, key.source.value, key.kind.name, key.id, ::Place).executeAsList()

    private companion object {
        const val COUNTED = 1_000

        /** What older SQLite takes in one statement is 999. */
        const val MAX_BOUND = 500
    }
}
