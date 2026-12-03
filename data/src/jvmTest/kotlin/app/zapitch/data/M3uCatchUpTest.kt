package app.zapitch.data

import app.zapitch.data.provider.Providers
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.StreamFormat
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The tags and placeholders Kodi's IPTV Simple, TiviMate and others read. */
class M3uCatchUpTest {
    private val account = ProviderAccount.M3u("http://tv.example/list.m3u")
    private var playlist = ""
    private val providers = Providers(HttpClient(MockEngine { respond(playlist) }), Dispatchers.Unconfined)

    private val start = Instant.parse("2026-11-29T19:30:05Z").toEpochMilliseconds()
    private val end = Instant.parse("2026-11-29T20:30:05Z").toEpochMilliseconds()
    private val now = Instant.parse("2026-11-29T21:00:05Z").toEpochMilliseconds()

    private suspend fun channels(text: String): List<CatalogChannel> {
        playlist = text
        val all = mutableListOf<CatalogChannel>()
        providers.load(account) { all += it }
        return all
    }

    private suspend fun recording(channel: CatalogChannel): String =
        providers.locate(account, channel.stream, Programme("A", null, start, end), StreamFormat.MpegTs, now).url

    private suspend fun recordingOf(
        tags: String,
        live: String,
    ): String = recording(channels("#EXTM3U\n#EXTINF:-1 $tags,A\n$live").single())

    @Test
    fun defaultUsesTheSourceAndFillsInEveryKindOfPlaceholder() =
        runTest {
            val url =
                recordingOf(
                    "catchup=\"default\" catchup-days=\"7\" catchup-source=\"http://r/a?s={utc}&e=\${end}&n={lutc}" +
                        "&d={duration}&m={duration:60}&o={offset:1}&t={Y}-{m}-{d}T{H}:{M}:{S}&f={utc:Y/m/d}&x={unknown}\"",
                    "http://s/1.ts",
                )
            val (s, e, n) = listOf(start, end, now).map { it / 1000 }
            assertEquals(
                "http://r/a?s=$s&e=$e&n=$n&d=3600&m=60&o=${n - s}&t=2026-11-29T19:30:05&f=2026/11/29&x={unknown}",
                url,
            )
        }

    @Test
    fun appendAndShiftBuildOnTheLiveAddress() =
        runTest {
            val s = start / 1000
            val n = now / 1000
            assertEquals(
                "http://s/1.ts?start=$s",
                recordingOf("catchup=\"append\" catchup-source=\"?start={utc}\"", "http://s/1.ts"),
            )
            assertEquals("http://s/1.ts?utc=$s&lutc=$n", recordingOf("catchup=\"shift\"", "http://s/1.ts"))
            assertEquals("http://s/1.ts?k=1&utc=$s&lutc=$n", recordingOf("timeshift=\"3\"", "http://s/1.ts?k=1"))
        }

    @Test
    fun flussonicAndXtreamAddressesAreWorkedOutFromTheLiveOne() =
        runTest {
            val s = start / 1000
            assertEquals(
                "http://f/ch/index-$s-3600.m3u8?token=t",
                recordingOf("catchup=\"flussonic\"", "http://f/ch/index.m3u8?token=t"),
            )
            assertEquals(
                "http://f/ch/timeshift_abs-$s.ts?token=t",
                recordingOf("catchup=\"fs\"", "http://f/ch/mpegts?token=t"),
            )
            assertEquals(
                "http://x:8080/timeshift/u/p/60/2026-11-29:19-30/42.ts",
                recordingOf("catchup=\"xc\"", "http://x:8080/live/u/p/42.ts"),
            )
        }

    @Test
    fun theFirstLineSetsTagsForAllAndAnEntryOverridesThem() =
        runTest {
            val all =
                channels(
                    "#EXTM3U url-tvg=\"http://g\" catchup=\"shift\" catchup-days=\"5\"\n" +
                        "#EXTINF:-1,A\nhttp://s/1\n" +
                        "#EXTINF:-1 catchup-days=\"2\",B\nhttp://s/2\n" +
                        "#EXTINF:-1 catchup-days=\"0\",C\nhttp://s/3\n",
                )
            assertEquals(listOf(5, 2, 0), all.map { it.archiveDays })
            assertEquals(null, all[2].stream.catchUp)
        }

    @Test
    fun withoutDaysOneIsAssumed() =
        runTest {
            assertEquals(1, channels("#EXTM3U\n#EXTINF:-1 catchup=\"shift\",A\nhttp://s/1").single().archiveDays)
        }

    @Test
    fun tagsThatMakeNoAddressGiveNoRecordings() =
        runTest {
            listOf(
                "catchup=\"default\" catchup-days=\"3\"",
                "catchup=\"flussonic\" catchup-days=\"3\"",
                "catchup=\"xc\" catchup-days=\"3\"",
                "catchup=\"vod\" catchup-days=\"3\"",
                "catchup-days=\"3\"",
            ).forEach { tags ->
                val channel = channels("#EXTM3U\n#EXTINF:-1 $tags,A\nhttp://s/live.ts").single()
                assertEquals(0, channel.archiveDays, tags)
                assertEquals(null, channel.stream.catchUp, tags)
            }
        }

    @Test
    fun theLoginInATemplateIsNeverPrinted() =
        runTest {
            val channel = channels("#EXTM3U\n#EXTINF:-1 catchup=\"xc\",A\nhttp://x/live/user/s3cret/1.ts").single()
            assertEquals(false, "s3cret" in channel.stream.toString())
        }
}
