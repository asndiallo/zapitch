package app.zapitch.data

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.SqlSourceStore
import app.zapitch.data.sql.SqlTitleDetailsStore
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Season
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.SavedTitleDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SqlTitleDetailsTest {
    private val driver = memoryDriver()
    private val db = ZapitchDatabase(driver)
    private val io = Dispatchers.Unconfined
    private val sources = SqlSourceStore(db, io)
    private val store = SqlTitleDetailsStore(db, io)

    private fun movie(
        source: SourceId,
        id: Long,
    ) = TitleKey(source, TitleKind.Movie, id)

    @AfterTest
    fun close() = driver.close()

    @Test
    fun everythingComesBackAsItWas() =
        runTest {
            val source = sources.create("S")
            val episodes =
                listOf(
                    Episode(1, 1, 1, "\"Début\" 开始", "mkv", 1500, "http://e", "It\nstarts"),
                    Episode(2, 1, 2, "", "mp4"),
                )
            val whole = TitleDetails("Plot", "Drama", "A, B", 5400, listOf(Season(1, episodes)), "http://w", "D")
            store.save(movie(source, 1), whole, 5)
            store.save(movie(source, 1).copy(kind = TitleKind.Show), TitleDetails("Another"), 6)
            assertEquals(SavedTitleDetails(whole, 5), store.saved(movie(source, 1)))
            store.save(movie(source, 1), TitleDetails("New"), 7)
            assertEquals(SavedTitleDetails(TitleDetails("New"), 7), store.saved(movie(source, 1)))
        }

    @Test
    fun thoseSavedLongestAgoMakeRoom() =
        runTest {
            val source = sources.create("S")
            val small = SqlTitleDetailsStore(db, io, maxCharacters = 250)
            (1L..3L).forEach { small.save(movie(source, it), TitleDetails("x".repeat(90)), atEpochMillis = it) }
            assertEquals(listOf(false, true, true), (1L..3L).map { small.saved(movie(source, it)) != null })
        }

    @Test
    fun oneTooLongForARowIsLeftOut() =
        runTest {
            val key = movie(sources.create("S"), 1)
            store.save(key, TitleDetails("x".repeat(600_000)), 1)
            assertNull(store.saved(key))
        }

    @Test
    fun whatCannotBeReadIsAskedForAgain() =
        runTest {
            val source = sources.create("S")
            db.titleQueries.saveDetails(source.value, "Movie", 1, 1, 3, "{\"s\":5}")
            assertNull(store.saved(movie(source, 1)))
        }

    @Test
    fun theyGoWithTheirSource() =
        runTest {
            val source = sources.create("S")
            store.save(movie(source, 1), TitleDetails("Plot"), 1)
            sources.remove(source)
            store.save(movie(source, 2), TitleDetails("Late"), 2)
            assertEquals(emptyList(), db.titleQueries.savedDetailsSizes().executeAsList())
        }
}
