package app.zapitch.tv

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.SqlSimilarTitles
import app.zapitch.data.sql.SqlTitleWriter
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.tv.di.appDatabaseDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Opening a title asks for its series by an index, which Android's older SQLite refuses unless the order is its too. */
@RunWith(AndroidJUnit4::class)
class SimilarTitlesTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun cleanUp() {
        context.deleteDatabase(NAME)
    }

    @Test
    fun aSeriesIsFoundOnAndroidsOwnDatabase() {
        context.deleteDatabase(NAME)
        val driver = appDatabaseDriver(context, NAME)
        val db = ZapitchDatabase(driver)
        val source = SourceId(1)
        val found =
            runBlocking {
                driver.execute(null, "INSERT INTO source(id, name) VALUES (1, 'S')", 0)
                driver.execute(null, "INSERT INTO profile(id, name, color) VALUES (1, 'P', 'Sky')", 0)
                driver.execute(null, "INSERT INTO profileSource(profileId, sourceId) VALUES (1, 1)", 0)
                val writer = SqlTitleWriter(db, Dispatchers.IO)
                writer.replaceCategories(source, TitleKind.Movie, listOf(CatalogCategory("1", "EN| FAMILY", "EN")), 5)
                val titles = listOf("Paper Kites", "Paper Kites 2", "Northern Lines")
                writer.addTitles(
                    source,
                    TitleKind.Movie,
                    titles.mapIndexed {
                        index,
                        name,
                        ->
                        CatalogTitle(index + 1L, listOf("1"), name, year = 2010 + index)
                    },
                )
                val first = Title(TitleKey(source, TitleKind.Movie, 1), "Paper Kites", year = 2010)
                SqlSimilarTitles(db, ProfileId(1), Dispatchers.IO).sameSeries(first)
            }
        assertEquals(listOf("Paper Kites 2"), found.map { it.name })
        driver.close()
    }

    private companion object {
        const val NAME = "similar-test.db"
    }
}
