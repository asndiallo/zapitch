package app.zapitch.data

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.SqlGroupSelection
import app.zapitch.data.sql.SqlProfileStore
import app.zapitch.data.sql.SqlSourceStore
import app.zapitch.data.sql.SqlTitleReader
import app.zapitch.data.sql.SqlTitleWriter
import app.zapitch.data.sql.SqlWatchStore
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SqlTitlesTest {
    private val driver =
        memoryDriver()
    private val db = ZapitchDatabase(driver)
    private val io = Dispatchers.Unconfined
    private val sources = SqlSourceStore(db, io)
    private val profiles = SqlProfileStore(db, io)
    private val writer = SqlTitleWriter(db, io)
    private val movie = TitleKind.Movie
    private val show = TitleKind.Show
    private val categories = listOf("A", "B").map { CatalogCategory(it, "EN| $it", "EN") }

    private fun title(
        id: Long,
        name: String,
        vararg categoryIds: String,
    ) = CatalogTitle(id, categoryIds.toList(), name, "http://p", 2020, 7.5, "4K", "mkv")

    private suspend fun source() =
        sources.create("S").also { writer.replaceCategories(it, movie, categories, atEpochMillis = 5) }

    private suspend fun profile(of: SourceId): ProfileId = profiles.create("P", ProfileColor.Sky, setOf(of))

    private fun reader(profile: ProfileId) = SqlTitleReader(db, profile, io)

    private fun watch(profile: ProfileId) = SqlWatchStore(db, profile, io)

    private fun key(
        source: SourceId,
        id: String,
    ) = TitleCategoryKey(source, movie, id)

    @AfterTest
    fun close() = driver.close()

    @Test
    fun storesCategoriesThenTitlesInOrder() =
        runTest {
            val source = source()
            val reader = reader(profile(source))
            assertEquals(listOf("A", "B"), reader.categories(movie).first().map { it.key.id })
            assertEquals(emptyList(), reader.categories(show).first())
            writer.replaceTitles(key(source, "A"), listOf(title(2, "Two"), title(1, "One")), 9)
            val stored = reader.titles(key(source, "A")).first()
            assertEquals(listOf(2L, 1L), stored.map { it.key.id })
            assertEquals(Title(TitleKey(source, movie, 2), "Two", "http://p", 2020, 7.5, "4K", "mkv"), stored.first())
            assertEquals(listOf(5L, 9L, 0L), listOf(null, "A", "B").map { writer.loadedAt(source, movie, it) })
        }

    @Test
    fun similarTitlesShareMostGenresFirstThenRating() =
        runTest {
            val source = sources.create("S")
            writer.replaceCategories(source, show, categories, atEpochMillis = 5)

            fun show(
                id: Long,
                genre: String?,
                rating: Double?,
            ) = CatalogTitle(id, listOf("A"), "Show $id", rating = rating, genre = genre)
            writer.replaceTitles(
                TitleCategoryKey(source, show, "A"),
                listOf(
                    show(1, "Drama / Crime & Mystery", 7.0),
                    show(2, "Drama", 9.0),
                    show(3, "Crime / Drama", 6.0),
                    show(4, "Comedy", 9.5),
                    show(5, null, 8.0),
                    show(6, "Drama", null),
                ),
                9,
            )
            val reader = reader(profile(source))
            val one = TitleKey(source, show, 1)
            // Shares drama and crime, then drama by rating, unrated last; never itself, nor other genres.
            assertEquals(listOf(3L, 2L, 6L), reader.sameGenre(one, max = 10).map { it.key.id })
            assertEquals(listOf(3L), reader.sameGenre(one, max = 1).map { it.key.id })
            assertEquals(emptyList(), reader.sameGenre(TitleKey(source, show, 5), max = 10))
        }

    @Test
    fun aMovieGetsItsGenreFromItsDetails() =
        runTest {
            val source = source()
            writer.replaceTitles(key(source, "A"), listOf(title(1, "One"), title(2, "Two"), title(3, "Three")), 9)
            val reader = reader(profile(source))
            val one = TitleKey(source, movie, 1)
            assertEquals(emptyList(), reader.sameGenre(one, max = 10))
            writer.setGenre(one, "Horror, Thriller")
            writer.setGenre(TitleKey(source, movie, 3), "Thriller")
            writer.setGenre(TitleKey(source, movie, 2), "Comedy")
            assertEquals(listOf(3L), reader.sameGenre(one, max = 10).map { it.key.id })
        }

    @Test
    fun refreshingAMovieListKeepsTheGenreItsDetailsGave() =
        runTest {
            val source = source()
            writer.replaceTitles(key(source, "A"), listOf(title(1, "One"), title(2, "Two")), 9)
            writer.setGenre(TitleKey(source, movie, 1), "Drama")
            writer.setGenre(TitleKey(source, movie, 2), "Drama")
            writer.replaceTitles(key(source, "A"), listOf(title(1, "One"), title(2, "Two")), 10)
            assertEquals(
                listOf(2L),
                reader(profile(source)).sameGenre(TitleKey(source, movie, 1), max = 10).map { it.key.id },
            )
        }

    @Test
    fun aGenreFromAnEarlierBatchStillMatches() =
        runTest {
            val source = sources.create("S")
            writer.replaceCategories(source, show, categories, atEpochMillis = 5)

            fun show(id: Long) = CatalogTitle(id, listOf("A"), "Show $id", genre = "Drama / Crime")
            writer.addTitles(source, show, listOf(show(1)))
            writer.addTitles(source, show, listOf(show(2)))
            assertEquals(
                listOf(2L),
                reader(profile(source)).sameGenre(TitleKey(source, show, 1), max = 10).map { it.key.id },
            )
        }

    @Test
    fun genresAreMatchedWholeAndLiterally() =
        runTest {
            val source = source()
            writer.replaceTitles(key(source, "A"), (1L..4).map { title(it, "T$it") }, 9)
            listOf(1L to "100%", 2L to "1000", 3L to "Drama", 4L to "Docudrama").forEach { (id, genre) ->
                writer.setGenre(TitleKey(source, movie, id), genre)
            }
            val reader = reader(profile(source))
            assertEquals(emptyList(), reader.sameGenre(TitleKey(source, movie, 1), max = 10))
            assertEquals(emptyList(), reader.sameGenre(TitleKey(source, movie, 3), max = 10))
        }

    @Test
    fun similarTitlesFallBackToTheCategoryAndHideWhatTheProfileHides() =
        runTest {
            val source = sources.create("S")
            writer.replaceCategories(
                source,
                movie,
                listOf(CatalogCategory("A", "EN| Kids", "EN"), CatalogCategory("B", "ADULT| Late", "ADULT")),
                atEpochMillis = 5,
            )
            writer.replaceTitles(key(source, "A"), listOf(title(3, "Three"), title(1, "One"), title(2, "Two")), 9)
            writer.replaceTitles(key(source, "B"), listOf(title(1, "One"), title(4, "Four")), 9)
            listOf(1L, 2L, 4L).forEach { writer.setGenre(TitleKey(source, movie, it), "Drama") }
            val profile = profile(source)
            val one = TitleKey(source, movie, 1)
            assertEquals(listOf(3L, 4L, 2L), reader(profile).sameCategory(one, max = 10).map { it.key.id })
            assertEquals(setOf(2L, 4L), reader(profile).sameGenre(one, max = 10).map { it.key.id }.toSet())

            val groups = SqlGroupSelection(db, profile, io)
            groups.setSelected(groups.groups().first().first { it.name == "EN" }, true)
            assertEquals(listOf(3L, 2L), reader(profile).sameCategory(one, max = 10).map { it.key.id })
            assertEquals(listOf(2L), reader(profile).sameGenre(one, max = 10).map { it.key.id })
        }

    @Test
    fun removingASourceForgetsItsGenres() =
        runTest {
            val source = source()
            writer.replaceTitles(key(source, "A"), listOf(title(1, "One")), 9)
            writer.setGenre(TitleKey(source, movie, 1), "Drama")
            sources.remove(source)
            assertEquals(
                0L,
                db.titleQueries
                    .genresOf(source.value, movie.name, 1)
                    .executeAsList()
                    .size
                    .toLong(),
            )
        }

    @Test
    fun refreshingCategoriesKeepsLoadedOnesAndDropsMissingOnes() =
        runTest {
            val source = source()
            listOf("A", "B").forEach { writer.replaceTitles(key(source, it), listOf(title(1, "One")), 9) }
            writer.replaceCategories(source, movie, categories.take(1), 20)
            val reader = reader(profile(source))
            assertEquals(9, writer.loadedAt(source, movie, "A"))
            assertEquals(1, reader.titles(key(source, "A")).first().size)
            assertEquals(0, reader.titles(key(source, "B")).first().size)
        }

    @Test
    fun newestComesFirstAcrossKindsOfWhatTheProfileSees() =
        runTest {
            val source = sources.create("S")
            writer.replaceCategories(
                source,
                movie,
                listOf(CatalogCategory("A", "EN| Films", "EN"), CatalogCategory("B", "ADULT| Late", "ADULT")),
                atEpochMillis = 5,
            )
            writer.replaceCategories(source, show, listOf(CatalogCategory("S", "EN| Shows", "EN")), atEpochMillis = 5)
            writer.addTitles(
                source,
                movie,
                listOf(
                    title(1, "Old", "A").copy(addedAtMillis = 100),
                    title(2, "Undated", "A"),
                    title(3, "Hidden", "B").copy(addedAtMillis = 900),
                    title(4, "New", "A").copy(addedAtMillis = 500),
                ),
            )
            writer.addTitles(source, show, listOf(title(5, "Episode added", "S").copy(addedAtMillis = 700)))
            val profile = profile(source)
            assertEquals(
                listOf("Hidden", "Episode added", "New", "Old"),
                reader(profile).newest(10).first().map { it.name },
            )
            assertEquals(listOf("Hidden", "Episode added"), reader(profile).newest(2).first().map { it.name })

            val groups = SqlGroupSelection(db, profile, io)
            groups.setSelected(groups.groups().first().first { it.name == "EN" }, true)
            assertEquals(listOf("Episode added", "New", "Old"), reader(profile).newest(10).first().map { it.name })

            // A list downloaded again brings the provider's new date.
            writer.addTitles(source, movie, listOf(title(1, "Old", "A").copy(addedAtMillis = 1_000)))
            assertEquals(
                "Old",
                reader(profile)
                    .newest(1)
                    .first()
                    .single()
                    .name,
            )
        }

    @Test
    fun aRowHasTheFirstOfACategoryAndTheNewestOfItsGroupOnly() =
        runTest {
            val source = sources.create("S")
            val other = sources.create("Not this profile's")
            listOf(source, other).forEach {
                writer.replaceCategories(
                    it,
                    movie,
                    categories + CatalogCategory("F", "FR| F", "FR"),
                    atEpochMillis = 5,
                )
            }
            writer.replaceTitles(
                key(source, "A"),
                listOf(title(1, "First"), title(2, "Second").copy(addedAtMillis = 200), title(3, "Third")),
                9,
                datedAfterMillis = 0,
            )
            // In two categories of the group, but once in its row.
            writer.replaceTitles(key(source, "B"), listOf(title(2, "Second").copy(addedAtMillis = 200)), 9, 0)
            writer.replaceTitles(key(source, "F"), listOf(title(4, "French").copy(addedAtMillis = 900)), 9, 0)
            writer.replaceTitles(key(other, "A"), listOf(title(5, "Elsewhere").copy(addedAtMillis = 950)), 9, 0)
            val reader = reader(profile(source))
            assertEquals(listOf("First", "Second"), reader.first(key(source, "A"), 2).map { it.name })
            assertEquals(listOf("Second"), reader.newestIn(movie, "EN", 10).map { it.name })
            assertEquals(listOf("French"), reader.newestIn(movie, "FR", 10).map { it.name })
            assertEquals(emptyList(), reader.newestIn(show, "EN", 10))
        }

    @Test
    fun datesOlderThanAskedAreLeftOut() =
        runTest {
            val source = source()
            val reader = reader(profile(source))
            val titles =
                listOf(title(1, "Old", "A").copy(addedAtMillis = 100), title(2, "New", "A").copy(addedAtMillis = 500))
            writer.addTitles(source, movie, titles, datedAfterMillis = 300)
            assertEquals(listOf("New"), reader.newest(10).first().map { it.name })
            writer.replaceTitles(key(source, "A"), titles, atEpochMillis = 9, datedAfterMillis = 50)
            assertEquals(listOf("New", "Old"), reader.newest(10).first().map { it.name })
            // Both still listed, dated or not.
            assertEquals(2, reader.titles(key(source, "A")).first().size)
        }

    @Test
    fun hiddenCountriesHideMoviesInBrowsingAndSearch() =
        runTest {
            val source = sources.create("S")
            writer.replaceCategories(
                source,
                movie,
                listOf(CatalogCategory("A", "EN| Kids", "EN"), CatalogCategory("B", "ADULT| Late", "ADULT")),
                atEpochMillis = 5,
            )
            writer.addTitles(
                source,
                movie,
                listOf(title(1, "Cartoon Night", "A"), title(2, "Late Night", "B"), title(3, "Night Uncategorized")),
            )
            val profile = profile(source)
            val groups = SqlGroupSelection(db, profile, io)
            // Movie-only groups can be chosen like live ones.
            assertEquals(listOf("EN", "ADULT"), groups.groups().first().map { it.name })
            assertEquals(3, reader(profile).search("night", setOf(movie)).first().size)

            groups.setSelected(groups.groups().first().first { it.name == "EN" }, true)
            assertEquals(listOf("A"), reader(profile).categories(movie).first().map { it.key.id })
            // Nothing says where an uncategorized movie belongs, so it goes with what's hidden.
            assertEquals(listOf("Cartoon Night"), reader(profile).search("night", setOf(movie)).first().map { it.name })

            val other = profile(source)
            assertEquals(3, reader(other).search("night", setOf(movie)).first().size)
        }

    @Test
    fun loadingEverythingFillsCategoriesAndSearch() =
        runTest {
            val source = source()
            val reader = reader(profile(source))
            assertEquals(false, reader.isComplete(movie).first())
            writer.addTitles(source, movie, listOf(title(1, "Dune Part Two", "A", "B"), title(2, "Heat", "B")))
            writer.markComplete(source, movie, 30)
            assertEquals(true, reader.isComplete(movie).first())
            assertEquals(listOf(2L, 1L), reader.titles(key(source, "B")).first().map { it.key.id })
            assertEquals(listOf("Dune Part Two"), reader.search("dune two", setOf(movie, show)).first().map { it.name })
            assertEquals(30, writer.loadedAt(source, movie, "B"))
            assertEquals(
                emptyList(),
                reader(profiles.create("Other", ProfileColor.Teal, emptySet())).search("heat", setOf(movie)).first(),
            )
        }

    @Test
    fun moviesAndShowsWithTheSameIdAreDifferent() =
        runTest {
            val source = source()
            writer.replaceCategories(source, show, categories, 5)
            writer.replaceTitles(key(source, "A"), listOf(title(1, "Movie")), 9)
            writer.replaceTitles(TitleCategoryKey(source, show, "A"), listOf(title(1, "Show")), 9)
            val reader = reader(profile(source))
            assertEquals("Movie", reader.find(TitleKey(source, movie, 1))?.name)
            assertEquals("Show", reader.find(TitleKey(source, show, 1))?.name)
            assertEquals(listOf("Show"), reader.search("o", setOf(show)).first().map { it.name })
            assertEquals(2, reader.search("o", setOf(movie, show)).first().size)
            writer.markComplete(source, show, 9)
            assertEquals(listOf(false, true), listOf(movie, show).map { reader.isComplete(it).first() })
        }

    private fun item(
        source: SourceId,
        kind: TitleKind,
        id: Long,
        episode: Long?,
        percent: Int,
    ) = ContinueItem(
        PlayableKey(TitleKey(source, kind, id), episode),
        "Name $id",
        null,
        season = episode?.let { 1 },
        number = episode?.toInt(),
        progress = Progress(percent * 1_000L, 100_000),
    )

    @Test
    fun aTitlesPictureShowsOnWhatToContinueOnceItsDetailsGaveIt() =
        runTest {
            val source = source()
            val store = watch(profile(source))
            store.record(item(source, movie, 1, null, 40), 1)
            assertEquals(
                null,
                store
                    .continueWatching()
                    .first()
                    .single()
                    .backdropUrl,
            )
            writer.setPicture(TitleKey(source, movie, 1), "wide")
            // Each new position replaces what was watched, and must not lose it.
            store.record(item(source, movie, 1, null, 50), 2)
            assertEquals(
                "wide",
                store
                    .continueWatching()
                    .first()
                    .single()
                    .backdropUrl,
            )
        }

    @Test
    fun continueWatchingIsNewestFirstOnePerShowAndUnfinished() =
        runTest {
            val source = source()
            val store = watch(profile(source))
            listOf(
                item(source, movie, 1, null, 40),
                item(source, show, 2, 11, 100),
                item(source, show, 2, 12, 5),
                item(source, movie, 3, null, 99),
                item(source, show, 4, 20, 50),
                item(source, show, 4, 21, 100),
            ).forEachIndexed { index, it -> store.record(it, index.toLong()) }
            assertEquals(listOf(12L, null), store.continueWatching().first().map { it.playable.episode })
            assertEquals(
                mapOf<Long?, Progress>(11L to Progress(100_000, 100_000), 12L to Progress(5_000, 100_000)),
                store.progressOf(TitleKey(source, show, 2)).first(),
            )
            assertEquals(Progress(40_000, 100_000), store.progress(PlayableKey(TitleKey(source, movie, 1))))
        }

    @Test
    fun historyKeepsFinishedTitlesUntilForgotten() =
        runTest {
            val source = source()
            val one = watch(profile(source))
            val two = watch(profile(source))
            listOf(one, two).forEach {
                it.record(item(source, movie, 1, null, 100), 1)
                it.record(item(source, show, 1, 11, 50), 2)
                it.record(item(source, show, 1, 12, 50), 3)
            }
            assertEquals(listOf(show, movie), one.history().first().map { it.playable.title.kind })
            one.forget(TitleKey(source, show, 1))
            assertEquals(emptyMap(), one.progressOf(TitleKey(source, show, 1)).first())
            assertEquals(listOf(movie), one.history().first().map { it.playable.title.kind })
            one.forgetEverything()
            assertEquals(emptyList(), one.history().first())
            assertEquals(2, two.history().first().size)
        }

    @Test
    fun myListBelongsToOneProfileAndGoesWithItsSource() =
        runTest {
            val source = source()
            val one = watch(profile(source))
            val two = watch(profile(source))
            val title = Title(TitleKey(source, movie, 1), "One", "http://p", 2020, 7.5, "4K", "mkv")
            one.setInMyList(title, true, 1)
            assertEquals(listOf(title), one.myList().first())
            assertEquals(emptyList(), two.myList().first())
            one.setInMyList(title, false, 2)
            assertEquals(emptyList(), one.myList().first())
            one.setInMyList(title, true, 3)
            one.record(item(source, movie, 1, null, 40), 3)
            sources.remove(source)
            assertEquals(0, one.myList().first().size + one.continueWatching().first().size)
            assertEquals(null, one.progress(PlayableKey(title.key)))
        }

    @Test
    fun myListSortsFourWaysAndShowsOneKind() =
        runTest {
            val source = source()
            val list = watch(profile(source))

            fun kept(
                kind: TitleKind,
                id: Long,
                name: String,
                year: Int?,
                rating: Double?,
            ) = Title(TitleKey(source, kind, id), name, null, year, rating, "", "mkv")
            // Added in this order; equals keep the most recently added first.
            listOf(
                kept(movie, 1, "beta", 2020, 7.0),
                kept(show, 2, "Alpha", null, 8.0),
                kept(movie, 3, "gamma", 2024, null),
                kept(show, 4, "Delta", 2020, 7.0),
            ).forEachIndexed { at, title -> list.setInMyList(title, true, at.toLong()) }

            suspend fun ids(
                order: MyListOrder,
                kind: TitleKind? = null,
            ) = list.myList(kind, order).first().map { it.key.id }
            assertEquals(listOf(4L, 3L, 2L, 1L), ids(MyListOrder.Added))
            assertEquals(listOf(2L, 1L, 4L, 3L), ids(MyListOrder.Name))
            assertEquals(listOf(3L, 4L, 1L, 2L), ids(MyListOrder.Year))
            assertEquals(listOf(2L, 4L, 1L, 3L), ids(MyListOrder.Rating))
            assertEquals(listOf(3L, 1L), ids(MyListOrder.Added, movie))
            assertEquals(listOf(2L, 4L), ids(MyListOrder.Name, show))
        }

    @Test
    fun eachProfileKeepsItsOwnOrder() =
        runTest {
            val source = source()
            val one = watch(profile(source))
            val two = watch(profile(source))
            assertEquals(MyListOrder.Added, one.myListOrder().first())
            one.setMyListOrder(MyListOrder.Rating)
            assertEquals(MyListOrder.Rating, one.myListOrder().first())
            assertEquals(MyListOrder.Added, two.myListOrder().first())
        }
}
