package app.zapitch.tv

import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.media.tv.TvContract.WatchNextPrograms
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.HomeScreenLink
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.tv.homescreen.HomeScreenIntent
import app.zapitch.tv.homescreen.HomeScreenPictureProvider
import app.zapitch.tv.homescreen.HomeScreenPictures
import app.zapitch.tv.homescreen.WatchNextRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.FileNotFoundException

/** Against the TV's own store for the row. */
class HomeScreenRowTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val row = WatchNextRow(context, HomeScreenPictures(context), Dispatchers.IO)
    private val poster = context.cacheDir.resolve("poster.png")
    private val key = PlayableKey(TitleKey(SourceId(7), TitleKind.Show, 21), 305)
    private val item =
        ContinueItem(
            key,
            "Winter Signal",
            posterUrl = Uri.fromFile(poster).toString(),
            season = 1,
            number = 2,
            progress = Progress(600_000, 3_000_000),
            watchedAtEpochMillis = 1_000,
        )

    @Before
    fun setUp() {
        assumeTrue("This device has no such row", row.exists)
        poster.outputStream().use {
            Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        clear()
    }

    @After
    fun clear() = runBlocking { row.entries().forEach { row.remove(it) } }

    private fun <T> stored(
        column: String,
        value: Cursor.() -> T,
    ): T =
        context.contentResolver.query(WatchNextPrograms.CONTENT_URI, arrayOf(column), null, null, null)!!.use {
            it.moveToFirst()
            it.value()
        }

    @Test
    fun anEntryIsKeptMovedOnAndRemoved() =
        runBlocking {
            row.put(ProfileId(3), item, replacing = null)
            val first = row.entries().single()
            assertEquals(HomeScreenLink(ProfileId(3), key), first.link)
            assertEquals(1_000, first.watchedAtEpochMillis)
            assertFalse(first.dismissed)

            val picture = stored(WatchNextPrograms.COLUMN_POSTER_ART_URI) { getString(0) }
            val next =
                item.copy(
                    playable = key.copy(episode = 306),
                    progress = Progress(900_000, 3_000_000),
                    watchedAtEpochMillis = 2_000,
                )
            row.put(ProfileId(3), next, first)
            val moved = row.entries().single()
            assertEquals(first.id, moved.id)
            assertEquals(306L, moved.link?.playable?.episode)
            assertEquals(900_000, stored(WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS) { getInt(0) })
            // The same show keeps its picture.
            assertEquals(picture, stored(WatchNextPrograms.COLUMN_POSTER_ART_URI) { getString(0) })

            row.remove(moved)
            assertTrue(row.entries().isEmpty())
            assertEquals(
                0,
                HomeScreenPictures
                    .folder(context)
                    .listFiles()
                    .orEmpty()
                    .size,
            )
        }

    @Test
    fun thePictureIsACopyThatOnlyItsNameOpens() =
        runBlocking {
            row.put(ProfileId(3), item, replacing = null)
            val picture = Uri.parse(stored(WatchNextPrograms.COLUMN_POSTER_ART_URI) { getString(0) })
            assertEquals("${context.packageName}.pictures", picture.authority)
            context.contentResolver.openInputStream(picture)!!.use { assertTrue(it.read() >= 0) }
            val provider = HomeScreenPictureProvider().apply { attachInfo(context, null) }
            assertThrows(FileNotFoundException::class.java) {
                provider.openFile(Uri.parse("content://${picture.authority}/..%2F..%2Fdatabases"), "r")
            }
            Unit
        }

    @Test
    fun theIntentTheHomeScreenKeepsOpensTheSameTitle() =
        runBlocking {
            row.put(ProfileId(3), item, replacing = null)
            val kept = stored(WatchNextPrograms.COLUMN_INTENT_URI) { getString(0) }
            val intent = Intent.parseUri(kept, Intent.URI_INTENT_SCHEME)
            assertEquals(HomeScreenLink(ProfileId(3), key), HomeScreenIntent.read(intent))
            assertEquals(MainActivity::class.java.name, intent.component?.className)
        }

    @Test
    fun anIntentThatIsNotOursOpensNothing() {
        assertNull(HomeScreenIntent.read(Intent(Intent.ACTION_MAIN)))
        listOf("", "1/2/Movie/3", "1/2/Radio/3/-", "1/x/Movie/3/-", "1/2/Show/3/x").forEach {
            assertNull(it, HomeScreenIntent.parse(it))
        }
        val movie = HomeScreenLink(ProfileId(1), PlayableKey(TitleKey(SourceId(2), TitleKind.Movie, 3)))
        assertEquals(movie, HomeScreenIntent.parse(HomeScreenIntent.write(movie)))
    }
}
