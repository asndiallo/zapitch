package app.zapitch.tv

import android.content.Context
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.zapitch.core.CopyText
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.provider.Providers
import app.zapitch.data.sql.SqlCatalogReader
import app.zapitch.data.sql.SqlCatalogWriter
import app.zapitch.data.sql.SqlGroupSelection
import app.zapitch.data.sql.SqlGuideReader
import app.zapitch.data.sql.SqlGuideWriter
import app.zapitch.data.sql.SqlProfileStore
import app.zapitch.data.sql.SqlSourceStore
import app.zapitch.data.sql.SqlTitleReader
import app.zapitch.data.sql.SqlTitleWriter
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.usecase.RefreshGuide
import app.zapitch.domain.usecase.RefreshSource
import app.zapitch.tv.di.appDatabaseDriver
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Times Search's three queries on a database at a large provider's size, with the readers the app uses, on Android's
 * SQLite. Channels come from a real playlist read the way the app reads it; films, shows and programmes are invented
 * by [InventedCatalog]. Runs only when `scripts/measure-search.sh` names a playlist: builds don't fetch one.
 */
@RunWith(AndroidJUnit4::class)
class SearchAtSizeTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val arguments = InstrumentationRegistry.getArguments()
    private val io = Dispatchers.IO
    private val clock = Clock { System.currentTimeMillis() }
    private var driver: SqlDriver? = null

    @After
    fun cleanUp() {
        driver?.close()
        // Kept when asked, to look into with sqlite3 after copying it off the emulator.
        if (argument("keep", 0) == 0) context.deleteDatabase(DATABASE)
    }

    @Test
    fun timesSearchAtSize() {
        val playlist = arguments.getString("playlist")
        assumeTrue("No playlist named", playlist != null)
        context.deleteDatabase(DATABASE)
        val driver = appDatabaseDriver(context, DATABASE).also { driver = it }
        val db = ZapitchDatabase(driver)
        runBlocking {
            val sources = fill(db, checkNotNull(playlist))
            val profile = SqlProfileStore(db, io, CopyText.OfProfile).create("P", ProfileColor.Sky, sources.toSet())
            chooseGroups(
                db,
                profile,
                arguments
                    .getString("groups")
                    .orEmpty()
                    .split(",")
                    .filter { it.isNotBlank() }
                    .toSet(),
            )
            report(
                "data: ${count(driver, "channel")} channels in ${sources.size} sources, " +
                    "${count(driver, "programme")} programmes, ${count(driver, "title")} titles, " +
                    "database ${context.getDatabasePath(DATABASE).length() / MEGABYTE} MB",
            )
            val channels = SqlCatalogReader(db, profile, io)
            val titles = SqlTitleReader(db, profile, io)
            val guide = SqlGuideReader(db, profile, io)
            val kinds = TitleKind.entries.toSet()
            for (text in QUERIES) {
                val found = IntArray(3)
                val channelTimes = time { found[0] = channels.channels(ChannelQuery.Search(text)).first().size }
                val titleTimes = time { found[1] = titles.search(text, kinds).first().size }
                val guideTimes = time { found[2] = guide.search(text, clock.epochMillis(), GUIDE_MATCHES).size }
                // At once, as Search asks for them.
                val allTimes =
                    time {
                        coroutineScope {
                            listOf(
                                async { channels.channels(ChannelQuery.Search(text)).first() },
                                async { titles.search(text, kinds).first() },
                                async { guide.search(text, clock.epochMillis(), GUIDE_MATCHES) },
                            ).forEach { it.await() }
                        }
                    }
                report(
                    "\"$text\": channels ${channelTimes.summary()} (${found[0]} found), " +
                        "titles ${titleTimes.summary()} (${found[1]}), programmes ${guideTimes.summary()} " +
                        "(${found[2]}), all three ${allTimes.summary()}",
                )
            }
        }
    }

    /** The playlist once per source, the guide for the first sources, and the films and shows of the first. */
    private suspend fun fill(
        db: ZapitchDatabase,
        playlist: String,
    ): List<SourceId> {
        val vault = OneAccount(ProviderAccount.M3u(playlist))
        val sources = SqlSourceStore(db, io)
        val guideWriter = TimedGuideWriter(SqlGuideWriter(db, io))
        val invented = InventedCatalog()
        val refresh = RefreshSource(Providers(HttpClient(OkHttp), io), SqlCatalogWriter(db, io), vault, clock)
        val made = List(argument("sources", 3)) { sources.create("S$it") }
        timed("channels") { made.forEach { refresh(it) } }
        timed("guide") {
            for (source in made.take(argument("guideSources", 1))) {
                val wanted = guideWriter.wantedIds(source)
                val now = clock.epochMillis()
                val guide =
                    RefreshGuide(
                        { _, onBatch ->
                            // In batches as large as a downloaded guide's.
                            wanted
                                .asSequence()
                                .flatMap { invented.programmes(it, now - GUIDE_PAST, now + GUIDE_AHEAD) }
                                .chunked(GUIDE_BATCH)
                                .forEach(onBatch)
                        },
                        guideWriter,
                        vault,
                        clock,
                        NoGuideAddresses,
                        { _, _ -> },
                    )
                guide.all(setOf(source))
            }
        }
        report(
            "of which writing ${guideWriter.addingNanos / 1_000_000} ms, " +
                "finishing ${guideWriter.finishingNanos / 1_000_000} ms",
        )
        timed("titles") { addTitles(SqlTitleWriter(db, io), made.first(), invented) }
        return made
    }

    private suspend fun addTitles(
        writer: SqlTitleWriter,
        source: SourceId,
        invented: InventedCatalog,
    ) {
        val sizes = listOf(TitleKind.Movie to argument("movies", 60_000), TitleKind.Show to argument("shows", 15_000))
        for ((kind, count) in sizes) {
            val categories = invented.categories(if (kind == TitleKind.Movie) 120 else 60, kind.name)
            writer.replaceCategories(source, kind, categories, clock.epochMillis())
            var added = 0
            while (added < count) {
                val size = minOf(BATCH, count - added)
                val batch =
                    if (kind == TitleKind.Movie) {
                        invented.movies(added.toLong(), size, categories)
                    } else {
                        invented.shows(added.toLong(), size, categories)
                    }
                writer.addTitles(source, kind, batch, datedAfterMillis = 0)
                added += size
            }
        }
    }

    /** The countries and themes chosen in Settings, by name, in every source that has them. */
    private suspend fun chooseGroups(
        db: ZapitchDatabase,
        profile: ProfileId,
        names: Set<String>,
    ) {
        if (names.isEmpty()) return
        val selection = SqlGroupSelection(db, profile, io)
        val chosen = selection.groups().first().filter { it.name in names }
        chosen.forEach { selection.setSelected(it, true) }
        report("chose ${chosen.size} groups: ${chosen.joinToString { "${it.name} (${it.categoryCount})" }}")
    }

    private fun argument(
        name: String,
        default: Int,
    ): Int = arguments.getString(name)?.toInt() ?: default

    private suspend fun time(block: suspend () -> Unit): List<Long> {
        repeat(WARM_UPS) { block() }
        return List(ROUNDS) {
            val started = System.nanoTime()
            block()
            (System.nanoTime() - started) / 1_000_000
        }
    }

    private suspend fun timed(
        what: String,
        block: suspend () -> Unit,
    ) {
        val started = System.nanoTime()
        block()
        report("filled $what in ${(System.nanoTime() - started) / 1_000_000} ms")
    }

    /** Median and slowest. */
    private fun List<Long>.summary(): String = sorted().let { "${it[it.size / 2]}/${it.last()} ms" }

    private fun count(
        driver: SqlDriver,
        table: String,
    ): Long =
        driver
            .executeQuery(null, "SELECT count(*) FROM $table", { cursor ->
                cursor.next()
                QueryResult.Value(cursor.getLong(0) ?: 0)
            }, 0)
            .value

    private fun report(line: String) {
        Log.i(TAG, line)
    }

    private class OneAccount(
        private val account: ProviderAccount,
    ) : AccountVault {
        override suspend fun load(source: SourceId): ProviderAccount = account

        override suspend fun save(
            source: SourceId,
            account: ProviderAccount,
        ) = Unit

        override suspend fun remove(source: SourceId) = Unit
    }

    private object NoGuideAddresses : GuideAddresses {
        override suspend fun of(source: SourceId): List<String> = emptyList()

        override suspend fun save(
            source: SourceId,
            addresses: List<String>,
        ) = Unit

        override suspend fun remove(source: SourceId) = Unit
    }

    private companion object {
        const val TAG = "SearchAtSize"
        const val DATABASE = "search-at-size.db"
        const val MEGABYTE = 1_048_576
        const val BATCH = 2_000
        const val WARM_UPS = 2
        const val ROUNDS = 9
        const val GUIDE_MATCHES = 60
        const val GUIDE_BATCH = 500
        const val GUIDE_PAST = 3 * 3_600_000L
        const val GUIDE_AHEAD = 72 * 3_600_000L

        /**
         * One letter, which matches nearly everything; common words; two words; a brand; an accented word typed
         * with and without its accent; words nothing has, which read every row without stopping early; and mistyped
         * ones, which compare names after that.
         */
        val QUERIES =
            listOf(
                "a",
                "news",
                "the",
                "love",
                "night city",
                "bbc",
                "pokémon",
                "pokemon",
                "zqxj",
                "midnigth",
                "bein sprots",
                "dazn1",
            )
    }
}
