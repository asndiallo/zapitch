package app.zapitch.data

import app.zapitch.data.guide.XmltvParser
import app.zapitch.data.provider.Providers
import app.zapitch.domain.catalog.QualityParser
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.StreamHeaders
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.writeString
import kotlin.test.Test
import kotlin.test.assertEquals

/** Real public data from iptv-org, whose shapes hand-written samples miss. See `resources/iptv-org/README.md`. */
class IptvOrgSamplesTest {
    private fun sample(name: String): String =
        checkNotNull(javaClass.getResource("/iptv-org/$name")) { name }.readText()

    private suspend fun channels(): List<CatalogChannel> {
        val playlist = sample("playlist.m3u")
        val providers = Providers(HttpClient(MockEngine { respond(playlist) }), Dispatchers.Unconfined)
        val channels = mutableListOf<CatalogChannel>()
        providers.load(ProviderAccount.M3u("http://tv.example/index.m3u")) { channels += it }
        return channels
    }

    @Test
    fun readsEveryEntryWithItsGuideIdAndGroups() =
        runTest {
            val channels = channels()
            assertEquals(9, channels.size)
            val kzn = channels.single { it.guideId == "1KZNTV.za@SD" }
            assertEquals(listOf("Entertainment", "Family", "General"), kzn.categoryIds)
            assertEquals(null, channels.single { it.guideId == "4Afghanistan.fr@SD" }.logoUrl?.ifEmpty { null })
        }

    @Test
    fun keepsTheRequestHeadersTheStreamsNeed() =
        runTest {
            val headers = channels().associate { it.guideId to it.stream.headers }
            assertEquals(
                StreamHeaders(
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:134.0) Gecko/20100101 Firefox/134.0",
                    "http://www.radio2m.ma/",
                ),
                headers["2MMonde.ma@SD"],
            )
            assertEquals(StreamHeaders(), headers["00sReplay.us@SD"])
        }

    @Test
    fun separatesQualityFromNamesWithNotes() =
        runTest {
            val parsed = channels().map { QualityParser.parse(it.name) }.associateBy { it.title }
            assertEquals("1080P", parsed.getValue("3Cat Exclusiu 1 [Geo-blocked]").label)
            assertEquals("720P", parsed.getValue("3ABN TV Uganda [Not 24/7]").label)
            assertEquals("", parsed.getValue("00s Replay").label)
        }

    @Test
    fun readsTheGuideAndMatchesItsChannels() =
        runTest {
            val programmes = XmltvParser.parse(Buffer().apply { writeString(sample("guide.xml")) }).toList()
            assertEquals(6, programmes.size)
            assertEquals(setOf("140", "Channel1.us@HD", "Channel3.us"), programmes.map { it.guideId }.toSet())
            assertEquals(
                160 * 60_000L,
                programmes.first().programme.let {
                    it.endMillis -
                        it.startMillis
                },
            )
            val guided = channels().filter { channel -> programmes.any { it.guideId == channel.guideId } }
            assertEquals(listOf("Channel 1 (720p)"), guided.map { it.name })
        }
}
