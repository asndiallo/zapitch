package app.zapitch.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.guide.XmlAttributes
import app.zapitch.data.guide.XmltvParser
import app.zapitch.data.guide.XmltvTime
import app.zapitch.data.provider.Providers
import app.zapitch.data.sql.SqlCatalogWriter
import app.zapitch.data.sql.SqlGuideReader
import app.zapitch.data.sql.SqlGuideWriter
import app.zapitch.data.sql.SqlProfileStore
import app.zapitch.data.sql.SqlSourceStore
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.GuideKey
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.StreamSpec
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.GuideSource
import app.zapitch.domain.usecase.RefreshGuide
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.writeString
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GuideTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { ZapitchDatabase.Schema.create(it) }
    private val db = ZapitchDatabase(driver)
    private val io = Dispatchers.Unconfined
    private val writer = SqlGuideWriter(db, io)

    @AfterTest
    fun close() = driver.close()

    private fun parse(xml: String): List<CatalogProgramme> =
        XmltvParser.parse(Buffer().apply { writeString(xml) }).toList()

    @Test
    fun readsAttributesHoweverTheyAreWritten() {
        assertEquals(
            mapOf("a" to "1 = 2", "b:c" to "it's", "d" to "", "e" to "<&>"),
            XmlAttributes.parse("tag a=\"1 = 2\" b:c = \"it's\" d=''\n e='&lt;&amp;&gt;' f"),
        )
        listOf("tag", "tag a=", "tag a=b", "tag a=\"open", "= \"x\"").forEach {
            assertEquals(emptyMap(), XmlAttributes.parse(it), it)
        }
    }

    private fun programme(
        body: String,
        start: String = "20261129200000 +0100",
        stop: String = "20261129210000 +0100",
    ) = """<programme start="$start" stop="$stop" channel="a&amp;b.fr">$body</programme>"""

    @Test
    fun readsTimesWithAndWithoutZoneAndSeconds() {
        val utc = 1_795_978_800_000
        assertEquals(utc, XmltvTime.parse("20261129190000"))
        listOf(
            "20261129200000 +0100",
            "202611291900",
            "20261129190000 Z",
            "20261129143000 -0430",
            "20261129200000+01:00",
        ).forEach { assertEquals(utc, XmltvTime.parse(it), it) }
        listOf(null, "", "now", "20261399000000", "2026", "20261129190000 CET", "20261129190000 +1").forEach {
            assertEquals(null, XmltvTime.parse(it), "$it")
        }
    }

    @Test
    fun readsProgrammesAroundEverythingElse() {
        val found =
            parse(
                """<?xml version="1.0"?><!DOCTYPE tv SYSTEM "x.dtd"><!-- a > b <programme> --><tv>
                <channel id="a"><display-name>Not a title</display-name><icon src='http://x/?a>b'/></channel>
                ${programme(
                    "<title lang=\"fr\">L&apos;&#233;t&#xE9; &lt;3</title><title>Other</title><sub-title/>" +
                        "<desc><![CDATA[Goals & <b>more</b>]]></desc><category>Sport</category>",
                )}
                ${programme("<title></title>")}${programme("<title>Bad time</title>", start = "soon")}
                ${programme("<title>Last</title>")}</tv>""",
            )
        assertEquals(listOf("L'été <3", "Last"), found.map { it.programme.title })
        assertEquals("a&b.fr", found.first().guideId)
        assertEquals(listOf("Goals & <b>more</b>", null), found.map { it.programme.description })
        assertEquals(3_600_000, found.first().programme.let { it.endMillis - it.startMillis })
    }

    @Test
    fun anUnfinishedOrForeignDocumentEndsQuietlyOrFails() {
        assertEquals(1, parse("<tv>${programme("<title>A</title>")}<programme start=\"2026").size)
        assertEquals(0, parse("{\"user_info\":{}}").size)
        assertFailsWith<ProviderException> { parse("<tv>" + "x".repeat(400_000)) }
    }

    private val xml = "<tv>${programme("<title>A</title>")}</tv>"

    private fun gzip(text: String) =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.toByteArray()) } }.toByteArray()

    private val requested = mutableListOf<String>()
    private val providers =
        Providers(
            HttpClient(
                MockEngine { request ->
                    requested += request.url.encodedPath
                    when (request.url.encodedPath) {
                        "/xmltv.php" -> {
                            if (request.url.parameters["password"] == "p") {
                                respond(xml)
                            } else {
                                respond("", HttpStatusCode.Forbidden)
                            }
                        }

                        "/list.m3u" -> {
                            respond(
                                "#EXTM3U x-tvg-url=\"http://g/one.xml.gz, http://g/two.xml\"\n#EXTINF:-1,A\nhttp://s/1",
                            )
                        }

                        "/one.xml.gz" -> {
                            respond(gzip(xml))
                        }

                        "/two.xml" -> {
                            respond(xml)
                        }

                        else -> {
                            respond("#EXTM3U\n#EXTINF:-1,A\nhttp://s/1")
                        }
                    }
                },
            ),
            io,
        )

    private suspend fun titles(account: ProviderAccount): List<String> {
        val found = mutableListOf<CatalogProgramme>()
        providers.guide(account) { found += it }
        return found.map { it.programme.title }
    }

    @Test
    fun readsTheGuideOfEachKindOfProvider() =
        runTest {
            assertEquals(listOf("A"), titles(ProviderAccount.Xtream("http://tv.example", "u", "p")))
            assertEquals(listOf("A", "A"), titles(ProviderAccount.M3u("http://tv.example/list.m3u")))
            assertEquals(emptyList(), titles(ProviderAccount.M3u("http://tv.example/no-guide.m3u")))
            assertFailsWith<ProviderException.InvalidLogin> {
                titles(ProviderAccount.Xtream("http://tv.example", "u", "wrong"))
            }
        }

    private val hour = 3_600_000L

    private fun item(
        id: String,
        title: String,
        start: Long,
        hours: Long = 1,
    ) = CatalogProgramme(id, Programme(title, null, start * hour, (start + hours) * hour))

    private suspend fun source(): SourceId {
        val source = SqlSourceStore(db, io).create("S")
        val channels = listOf("ESPN.us", "bbc", null)
        SqlCatalogWriter(db, io).replace(
            source,
            emptyList(),
            channels.mapIndexed { index, id ->
                CatalogChannel(index + 1L, emptyList(), "C$index", guideId = id, stream = StreamSpec("$index"))
            },
            1,
        )
        return source
    }

    private suspend fun reader(source: SourceId) =
        SqlGuideReader(db, SqlProfileStore(db, io).create("P", ProfileColor.Sky, setOf(source)), io)

    private var now = 1_000 * hour
    private var failing = false
    private var offered = emptyList<CatalogProgramme>()

    private val vault =
        object : AccountVault {
            override suspend fun load(source: SourceId) = ProviderAccount.M3u("http://x")

            override suspend fun save(
                source: SourceId,
                account: ProviderAccount,
            ) = Unit

            override suspend fun remove(source: SourceId) = Unit
        }

    private val noAddedGuides =
        object : GuideAddresses {
            override suspend fun of(source: SourceId) = emptyList<String>()

            override suspend fun save(
                source: SourceId,
                addresses: List<String>,
            ) = Unit

            override suspend fun remove(source: SourceId) = Unit
        }

    private val refresh =
        RefreshGuide(
            GuideSource { _, onBatch ->
                onBatch(offered)
                if (failing) throw ProviderException.Unreachable()
            },
            writer,
            vault,
            { now },
            noAddedGuides,
            { _, _ -> },
        )

    @Test
    fun keepsOnlyUsableProgrammesOfChannelsTheUserHas() =
        runTest {
            val source = source()
            val reader = reader(source)
            offered =
                listOf(
                    item("espn.US", "On", 999, 2),
                    item("ESPN.us ", "Next", 1_001),
                    item("espn.us", "Over", 990),
                    item("espn.us", "Too far", 1_090),
                    item("espn.us", "Backwards", 1_002, -1),
                    item("espn.us", "Endless", 1_000, 30),
                    item("espn.us", " ", 1_003),
                    item("other", "Not ours", 1_000),
                )
            refresh.stale(setOf(source))
            val key = GuideKey(source, "espn.us")
            val found = reader.programmes(setOf(key, GuideKey(source, "bbc")), 0, Long.MAX_VALUE)
            assertEquals(mapOf(key to listOf("On", "Next")), found.mapValues { (_, all) -> all.map { it.title } })
            assertEquals(
                listOf("On"),
                reader
                    .programmes(setOf(key), now, now + 1)
                    .values
                    .single()
                    .map { it.title },
            )
            assertEquals(setOf(key), reader.covered(now, now + hour))
            assertEquals(emptySet(), reader.covered(now + 5 * hour, now + 6 * hour))
            assertEquals(emptySet(), reader(SqlSourceStore(db, io).create("Other")).covered(0, Long.MAX_VALUE))
        }

    @Test
    fun aFailedRefreshKeepsThePreviousGuideAndIsTriedAgain() =
        runTest {
            val source = source()
            val reader = reader(source)
            val key = GuideKey(source, "bbc")

            suspend fun titles() = reader.programmes(setOf(key), 0, Long.MAX_VALUE)[key].orEmpty().map { it.title }
            offered = listOf(item("bbc", "Old", 1_000))
            refresh.stale(setOf(source))
            offered = listOf(item("bbc", "Ignored, not due", 1_000))
            refresh.stale(setOf(source))
            assertEquals(listOf("Old"), titles())
            now += 13 * hour
            failing = true
            offered = listOf(item("bbc", "Half", 1_014))
            assertFailsWith<ProviderException> { refresh.stale(setOf(source)) }
            assertEquals(listOf("Old"), titles())
            failing = false
            offered = listOf(item("bbc", "New", 1_015))
            refresh.stale(setOf(source))
            assertEquals(listOf("New"), titles())
            offered = listOf(item("bbc", "Asked", 1_015))
            refresh.all(setOf(source))
            assertEquals(listOf("Asked"), titles())
        }

    @Test
    fun aRemovedSourceTakesItsGuideAlong() =
        runTest {
            val source = source()
            offered = listOf(item("bbc", "A", 1_000))
            refresh.all(setOf(source))
            SqlSourceStore(db, io).remove(source)
            assertEquals(0, writer.loadedAt(source))
            assertEquals(
                0,
                db.guideQueries
                    .programmes(source.value, listOf("bbc"), 0, Long.MAX_VALUE)
                    .executeAsList()
                    .size,
            )
        }

    @Test
    fun readsThousandsOfChannelsAtOnce() =
        runTest {
            val source = source()
            val reader = reader(source)
            writer.begin(source)
            writer.add(source, (1..1_200).map { item("c$it", "T$it", 1_000) })
            assertEquals(0, reader.programmes((1..1_200).map { GuideKey(source, "c$it") }.toSet(), 0, now * 2).size)
            writer.finish(source, now)
            assertEquals(1_200, reader.programmes((1..1_200).map { GuideKey(source, "c$it") }.toSet(), 0, now * 2).size)
            reader.changes().first()
        }
}
