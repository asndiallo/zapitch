package app.zapitch.data

import app.zapitch.data.provider.Providers
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamHeaders
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class M3uProviderTest {
    private val account = ProviderAccount.M3u("http://tv.example/lists/all.m3u?key=1")

    private fun providers(
        playlist: String,
        xtream: String? = null,
    ) = Providers(
        HttpClient(
            MockEngine { request ->
                when {
                    !request.url.encodedPath.endsWith("player_api.php") -> respond(playlist)
                    xtream != null -> respond(xtream)
                    else -> respond("", HttpStatusCode.NotFound)
                }
            },
        ),
        Dispatchers.Unconfined,
    )

    private suspend fun load(playlist: String): Pair<List<CatalogCategory>, List<CatalogChannel>> {
        val channels = mutableListOf<CatalogChannel>()
        val categories = providers(playlist).load(account) { channels += it }
        return categories to channels
    }

    @Test
    fun readsAttributesAndNamesContainingCommas() =
        runTest {
            val (categories, channels) =
                load(
                    "\uFEFF#EXTM3U\r\n#EXTINF:-1 tvg-id=\"espn\" tvg-logo=\"http://l/a,b.png\" catchup-days=\"3\" " +
                        "group-title=\"US| SPORTS\",ESPN, the one\r\n#EXTVLCOPT:x=y\r\nhttp://s/1.ts\r\n",
                )
            val channel = channels.single()
            assertEquals("ESPN, the one", channel.name)
            assertEquals("espn", channel.guideId)
            assertEquals("http://l/a,b.png", channel.logoUrl)
            assertEquals(0, channel.archiveDays)
            assertEquals("http://s/1.ts", channel.stream.ref)
            assertEquals(listOf(CatalogCategory("US| SPORTS", "US| SPORTS", "US")), categories)
        }

    @Test
    fun readsRequestHeadersFromBothPlaces() =
        runTest {
            val (_, channels) =
                load(
                    "#EXTM3U\n#EXTINF:-1 http-user-agent=\"UA, 1\",A\n#EXTVLCOPT:http-referrer=http://r/?a=b\n" +
                        "http://s/1\n#EXTINF:-1,B\nhttp://s/2",
                )
            assertEquals(StreamHeaders("UA, 1", "http://r/?a=b"), channels[0].stream.headers)
            assertEquals(StreamHeaders(), channels[1].stream.headers)
        }

    @Test
    fun channelsCanBeInSeveralGroups() =
        runTest {
            val (categories, channels) = load("#EXTM3U\n#EXTINF:-1 group-title=\"Animation; Kids\",A\nhttp://s/1")
            assertEquals(listOf("Animation", "Kids"), channels.single().categoryIds)
            assertEquals(listOf("Animation", "Kids"), categories.map { it.name })
        }

    @Test
    fun supportsGroupLinesAndMissingGroups() =
        runTest {
            val (categories) =
                load("#EXTM3U\n#EXTINF:-1,A\n#EXTGRP:News\nhttp://s/1\n#EXTINF:-1,B\nhttp://s/2")
            assertEquals(listOf("News", "Other"), categories.map { it.name })
        }

    @Test
    fun skipsOnDemandAndHeadings() =
        runTest {
            val (_, channels) =
                load(
                    "#EXTM3U\n#EXTINF:-1,Film\nhttp://s/movie/u/p/1.mkv\n#EXTINF:-1,## NEWS ##\nhttp://s/2\n" +
                        "#EXTINF:-1,Live\nhttp://s/3",
                )
            assertEquals(listOf("Live"), channels.map { it.name })
        }

    @Test
    fun resolvesRelativeUrls() =
        runTest {
            val (_, channels) = load("#EXTM3U\n#EXTINF:-1,A\nstream/1.m3u8")
            assertEquals("http://tv.example/lists/stream/1.m3u8", channels.single().stream.ref)
        }

    @Test
    fun idsSurviveChangedUrlsAndSeparateDuplicates() =
        runTest {
            val first = load("#EXTM3U\n#EXTINF:-1,A\nhttp://s/1?t=1\n#EXTINF:-1,A\nhttp://s/2?t=1").second
            val second = load("#EXTM3U\n#EXTINF:-1,A\nhttp://s/1?t=9\n#EXTINF:-1,A\nhttp://s/2?t=9").second
            assertEquals(first.map { it.id }, second.map { it.id })
            assertNotEquals(first[0].id, first[1].id)
        }

    @Test
    fun rejectsPagesAndSingleStreams() =
        runTest {
            listOf("", "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6,\nseg1.ts").forEach {
                assertFailsWith<ProviderException.UnexpectedResponse>(it) { providers(it).authenticate(account) }
            }
            assertFailsWith<ProviderException.WebPage> { providers("<html></html>").authenticate(account) }
        }

    @Test
    fun playsTheListedUrl() =
        runTest {
            val channel = load("#EXTM3U\n#EXTINF:-1,A\nhttp://s/1").second.single()
            assertEquals("http://s/1", providers("").locate(account, channel.stream, StreamFormat.Hls).url)
        }

    @Test
    fun upgradesXtreamLinksWhenTheServerAgrees() =
        runTest {
            val link = ProviderAccount.M3u("http://tv.example/get.php?username=u&password=p&type=m3u_plus")
            val playlist = "#EXTM3U\n#EXTINF:-1,A\nhttp://s/1"
            assertEquals(
                ProviderAccount.Xtream("http://tv.example", "u", "p"),
                providers(playlist, """{"user_info":{"auth":1,"status":"Active"}}""").authenticate(link),
            )
            assertEquals(link, providers(playlist).authenticate(link))
        }

    @Test
    fun aMovedPlaylistStaysAPlaylistAndKeepsItsChannelIds() =
        runTest {
            val playlist = "#EXTM3U\n#EXTINF:-1,A\nhttp://s/1"
            val xtream = """{"user_info":{"auth":1,"status":"Active"}}"""
            val link = "http://new.example/get.php?username=u&password=p"
            val providers = providers(playlist, xtream)
            assertEquals(ProviderAccount.M3u(link), providers.relocate(account, link))
            val ids =
                listOf(account, ProviderAccount.M3u(link)).map { from ->
                    mutableListOf<CatalogChannel>().also { found -> providers.load(from) { found += it } }.map { it.id }
                }
            assertEquals(ids[0], ids[1])
        }
}
