package app.zapitch.data

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.SqlGroupSelection
import app.zapitch.data.sql.SqlProfileStore
import app.zapitch.data.sql.SqlSimilarTitles
import app.zapitch.data.sql.SqlSourceStore
import app.zapitch.data.sql.SqlTitleReader
import app.zapitch.data.sql.SqlTitleWriter
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SqlSimilarTitlesTest {
    private val driver = memoryDriver()
    private val db = ZapitchDatabase(driver)
    private val io = Dispatchers.Unconfined
    private val writer = SqlTitleWriter(db, io)
    private val movie = TitleKind.Movie
    private val show = TitleKind.Show
    private var source = SourceId(0)
    private var profile = ProfileId(0)
    private val similar by lazy { SqlSimilarTitles(db, profile, io) }

    @AfterTest
    fun close() = driver.close()

    /** Each category is "GROUP| NAME". */
    private suspend fun list(
        kind: TitleKind,
        categories: List<String>,
        titles: List<CatalogTitle>,
    ) {
        source = SqlSourceStore(db, io).create("S")
        profile = SqlProfileStore(db, io, NameOnlyText).create("P", ProfileColor.Sky, setOf(source))
        val listed = categories.map { CatalogCategory(it, it, it.substringBefore('|')) }
        writer.replaceCategories(source, kind, listed, atEpochMillis = 5)
        writer.addTitles(source, kind, titles)
    }

    private fun title(
        id: Long,
        category: String,
        name: String = "T$id",
        year: Int? = 2020,
        genre: String? = null,
        rating: Double? = null,
    ) = CatalogTitle(id, listOf(category), name, year = year, genre = genre, rating = rating)

    private fun key(
        kind: TitleKind,
        id: Long,
    ) = TitleKey(source, kind, id)

    private suspend fun alike(
        kind: TitleKind,
        id: Long,
        max: Int = 10,
    ) = similar.sameThemes(key(kind, id), max).map { it.key.id }

    @Test
    fun showsShareWhatTheirGenresSayAndADramaIsNotEnough() =
        runTest {
            val all = "EN| ALL"
            list(
                show,
                listOf(all),
                listOf(
                    title(1, all, genre = "Drama / Crime & Mystery"),
                    title(2, all, genre = "Drama", rating = 10.0),
                    title(3, all, genre = "Crime / Mystère"),
                    title(4, all, genre = "Comedy"),
                    title(5, all),
                    title(6, all, genre = "Drama, Crime"),
                ),
            )
            assertEquals(listOf(3L, 6L), alike(show, 1))
            assertEquals(listOf(3L), alike(show, 1, max = 1))
            assertEquals(emptyList(), alike(show, 5))
        }

    @Test
    fun moviesWithoutAGenreAreKnownByTheirCategory() =
        runTest {
            val (uhd, horror, comedy) = listOf("EN| 4K MOVIES", "EN| HORROR/THRILLER", "EN| COMEDY")
            list(
                movie,
                listOf(uhd, horror, comedy),
                listOf(title(1, uhd), title(2, uhd), title(3, horror), title(4, comedy), title(5, horror)),
            )
            assertEquals(emptyList(), alike(movie, 1), "4K says nothing")
            assertEquals(listOf(5L), alike(movie, 3))
            writer.setGenre(key(movie, 1), "Horror")
            assertEquals(setOf(3L, 5L), alike(movie, 1).toSet())
            writer.setGenre(key(movie, 5), "Comedy")
            assertEquals(listOf(3L), alike(movie, 1), "its own genre says more than its category")
        }

    @Test
    fun aRefreshedListKeepsTheGenreDetailsGave() =
        runTest {
            val uhd = "EN| 4K MOVIES"
            val titles = listOf(title(1, uhd), title(2, uhd))
            list(movie, listOf(uhd), titles)
            listOf(1L, 2L).forEach { writer.setGenre(key(movie, it), "Horror") }
            writer.addTitles(source, movie, titles)
            assertEquals(listOf(2L), alike(movie, 1))
        }

    @Test
    fun titlesInMoreListsAndFromTheSameTimeComeFirst() =
        runTest {
            val (en, fr) = listOf("EN| HORROR", "FR| HORREUR")
            list(
                movie,
                listOf(en, fr),
                listOf(
                    title(1, en),
                    title(2, en, year = 1950),
                    title(3, en, name = "Known"),
                    title(4, en),
                    title(5, fr, name = "Known"),
                    title(6, fr),
                ),
            )
            assertEquals(listOf(3L, 4L, 2L), alike(movie, 1), "another language isn't suggested")
        }

    @Test
    fun aSeriesIsInOrderAndInOneLanguage() =
        runTest {
            val (en, fr) = listOf("EN| 4K", "FR| 4K")
            list(
                movie,
                listOf(en, fr),
                listOf(
                    title(1, en, "Night-Train", 2002),
                    title(2, en, "Night-Train 3", 2007),
                    title(3, en, "Night Train: Lost", 2004),
                    title(4, en, "Night Trainers", 2005),
                    title(5, fr, "Night-Train 2", 2004),
                    title(6, en, "100% Pure", 2004),
                    title(7, en, "100x Pure", 2004),
                ),
            )

            suspend fun series(id: Long) =
                similar
                    .sameSeries(checkNotNull(SqlTitleReader(db, profile, io).find(key(movie, id))))
                    .map { it.key.id }
            assertEquals(listOf(3L, 2L), series(1))
            assertEquals(emptyList(), series(4))
            assertEquals(emptyList(), series(6))
        }

    @Test
    fun whatAProfileHidesIsNotSuggested() =
        runTest {
            val (en, adult) = listOf("EN| HORROR", "ADULT| HORROR")
            list(movie, listOf(adult, en), listOf(title(1, en), title(2, en), title(3, adult)))
            writer.replaceTitles(
                TitleCategoryKey(source, movie, adult),
                listOf(title(3, adult), title(1, adult)),
                9,
            )
            val groups = SqlGroupSelection(db, profile, io)
            groups.setSelected(groups.groups().first().first { it.name == "EN" }, true)
            assertEquals(null, similar.groupOf(key(movie, 3)))
            assertEquals(emptyList(), alike(movie, 3))
            assertEquals("EN", similar.groupOf(key(movie, 1)))
            assertEquals(listOf(2L), alike(movie, 1))
            assertEquals(listOf(2L), similar.sameCategory(key(movie, 1), max = 10).map { it.key.id })
        }
}
