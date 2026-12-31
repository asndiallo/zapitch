package app.zapitch.data

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.SqlGroupSelection
import app.zapitch.data.sql.SqlProfileStore
import app.zapitch.data.sql.SqlSourceStore
import app.zapitch.data.sql.SqlTitleWriter
import app.zapitch.data.sql.SqlTopicSearch
import app.zapitch.domain.catalog.Topic
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SqlTopicSearchTest {
    private val driver = memoryDriver()
    private val db = ZapitchDatabase(driver)
    private val io = Dispatchers.Unconfined
    private val writer = SqlTitleWriter(db, io)
    private var source = SourceId(0)
    private var profile = ProfileId(0)

    @AfterTest
    fun close() = driver.close()

    private suspend fun list(
        kind: TitleKind,
        vararg titles: CatalogTitle,
    ) {
        if (source.value == 0L) {
            source = SqlSourceStore(db, io).create("S")
            profile = SqlProfileStore(db, io, NameOnlyText).create("P", ProfileColor.Sky, setOf(source))
        }
        val names = titles.flatMap { it.categoryIds }.distinct()
        val categories = names.map { CatalogCategory(it, it, it.substringBefore('|')) }
        writer.replaceCategories(source, kind, categories, atEpochMillis = 5)
        writer.addTitles(source, kind, titles.toList())
    }

    private fun title(
        id: Long,
        vararg categories: String,
        name: String = "T$id",
        year: Int? = 2020,
        genre: String? = null,
    ) = CatalogTitle(id, categories.toList(), name, year = year, genre = genre)

    private suspend fun find(
        text: String,
        kinds: Set<TitleKind> = TitleKind.entries.toSet(),
        category: String? = null,
    ): List<Long> {
        val within = category?.let { TitleCategoryKey(source, kinds.single(), it) }
        return SqlTopicSearch(db, profile, { NOW }, io)
            .find(checkNotNull(Topic.of(text)), kinds, within, max = 10)
            .map { it.key.id }
    }

    @Test
    fun aGenreIsTheTitlesOwnOrItsCategorys() =
        runTest {
            list(TitleKind.Movie, title(1, "EN| COMEDY"), title(2, "FR| COMÉDIE/DRAME"), title(3, "EN| WAR"))
            list(
                TitleKind.Show,
                title(4, "EN| NETFLIX", genre = "Comedy, Crime"),
                title(5, "EN| NETFLIX", genre = "Drama"),
            )
            assertEquals(setOf(1L, 2L, 4L), find("comedy").toSet())
            assertEquals(setOf(4L), find("comedy", setOf(TitleKind.Show)).toSet())
            assertEquals(emptyList(), find("western"))
        }

    @Test
    fun everyWordHasToFitThoughNotInOneCategory() =
        runTest {
            list(
                TitleKind.Show,
                title(1, "TR| TURKISH SERIES", genre = "Drama"),
                title(2, "TR| TURKISH SERIES", genre = "Comedy"),
                title(3, "TR| TURKISH SERIES", "EN| DRAMA"),
                title(4, "EN| DRAMA"),
            )
            assertEquals(setOf(1L, 3L), find("turkish drama").toSet())
            assertEquals(setOf(1L, 2L, 3L), find("turkish series").toSet())
            assertEquals(listOf(3L), find("turkish", setOf(TitleKind.Show), category = "EN| DRAMA"))
        }

    @Test
    fun recentAndWellKnownOnesComeFirst() =
        runTest {
            list(
                TitleKind.Movie,
                title(1, "EN| COMEDY", year = 1970),
                title(2, "EN| COMEDY", year = 2025),
                title(3, "EN| COMEDY", name = "Known", year = 2025),
                title(4, "EN| NEW", name = "Known", year = 2025),
                title(5, "EN| COMEDY", year = null),
            )
            assertEquals(listOf(3L, 2L, 5L, 1L), find("comedy"))
        }

    @Test
    fun whatAProfileHidesIsNotFound() =
        runTest {
            list(
                TitleKind.Show,
                title(1, "EN| DRAMA"),
                title(2, "ADULT| DRAMA"),
                title(3, "ADULT| LATE", genre = "Drama"),
            )
            val groups = SqlGroupSelection(db, profile, io)
            groups.setSelected(groups.groups().first().first { it.name == "EN" }, true)
            assertEquals(listOf(1L), find("drama"))
        }

    private companion object {
        /** Late 2025. */
        const val NOW = 1_764_000_000_000L
    }
}
