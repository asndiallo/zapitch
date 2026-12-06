package app.zapitch.tv

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.tv.di.appDatabaseDriver
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val driver = appDatabaseDriver(context, NAME)

    @After
    fun cleanUp() {
        driver.close()
        context.deleteDatabase(NAME)
    }

    @Test
    fun keepsAWriteAheadLog() {
        assertEquals("wal", text(driver, "PRAGMA journal_mode"))
    }

    // As Search reads while a guide is being written: the read must not wait for the write to end.
    @Test
    fun readsWhileAWriteIsUnderWay() {
        val writing = CountDownLatch(1)
        val read = CountDownLatch(1)
        val writer =
            thread {
                ZapitchDatabase(driver).transaction {
                    driver.execute(null, "INSERT INTO profile (name, color) VALUES ('P', 'Sky')", 0)
                    writing.countDown()
                    read.await(WRITE_HELD_SECONDS, TimeUnit.SECONDS)
                }
            }
        assertTrue(writing.await(WAIT_SECONDS, TimeUnit.SECONDS))
        thread {
            text(driver, "SELECT count(*) FROM profile")
            read.countDown()
        }
        assertTrue("The read waited for the write", read.await(WAIT_SECONDS, TimeUnit.SECONDS))
        writer.join()
    }

    private fun text(
        driver: SqlDriver,
        sql: String,
    ): String? =
        driver
            .executeQuery(null, sql, { cursor ->
                cursor.next()
                QueryResult.Value(cursor.getString(0))
            }, 0)
            .value

    private companion object {
        const val NAME = "app-database-test.db"
        const val WAIT_SECONDS = 2L
        const val WRITE_HELD_SECONDS = 6L
    }
}
