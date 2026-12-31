package app.zapitch.tv

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.QueryResult
import app.zapitch.tv.di.appDatabaseDriver
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Upgrades on Android's own SQLite, which is older and refuses statements the one of the other migration tests takes,
 * such as one with a few dozen calls inside each other.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseUpgradeTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun cleanUp() {
        context.deleteDatabase(NAME)
    }

    @Test
    fun version22KeepsTitlesAndWritesThemAsSearched() {
        context.deleteDatabase(NAME)
        context.openOrCreateDatabase(NAME, Context.MODE_PRIVATE, null).use { old ->
            old.createVersion22Titles()
            old.execSQL(
                "INSERT INTO title VALUES (4, 'Movie', 1, 'Amélie: L''Été', NULL, 2001, NULL, '', 'mkv', NULL, NULL)",
            )
            old.version = 22
        }
        val driver = appDatabaseDriver(context, NAME)
        val searched =
            driver.executeQuery(null, "SELECT searched FROM title WHERE name = 'Amélie: L''Été'", { cursor ->
                cursor.next()
                QueryResult.Value(cursor.getString(0))
            }, 0)
        assertEquals("amelie lete", searched.value)
        driver.close()
    }

    /** What the upgrade from 22 changes, as it was. */
    private fun SQLiteDatabase.createVersion22Titles() {
        execSQL(
            "CREATE TABLE title (sourceId INTEGER NOT NULL, kind TEXT NOT NULL, id INTEGER NOT NULL, " +
                "name TEXT NOT NULL, posterUrl TEXT, year INTEGER, rating REAL, quality TEXT NOT NULL, " +
                "extension TEXT NOT NULL, genreSet INTEGER, addedAt INTEGER, PRIMARY KEY (sourceId, kind, id))",
        )
        execSQL("CREATE INDEX titleByName ON title(length(name), name)")
    }

    private companion object {
        const val NAME = "upgrade-test.db"
    }
}
