package app.zapitch.data

import app.zapitch.data.provider.Providers
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamSpec
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

class XtreamCatchUpTest {
    private val account = ProviderAccount.Xtream("http://tv.example", "user", "p/w")
    private val stream = StreamSpec("7")
    private var zone = "Europe/Amsterdam"
    private var listings = ""

    private val providers =
        Providers(
            HttpClient(
                MockEngine { request ->
                    if (request.url.parameters["action"] == "get_simple_data_table") {
                        assertEquals("7", request.url.parameters["stream_id"])
                        respond(listings)
                    } else {
                        respond("""{"user_info":{"auth":1},"server_info":{"timezone":"$zone"}}""")
                    }
                },
            ),
            Dispatchers.Unconfined,
        )

    private fun millis(text: String) = Instant.parse(text).toEpochMilliseconds()

    private suspend fun url(
        start: String,
        end: String,
        format: StreamFormat = StreamFormat.MpegTs,
    ) = providers.locate(account, stream, Programme("A", null, millis(start), millis(end)), format, 0).url

    @Test
    fun readsWhatIsRecordedWhetherEncodedOrNot() =
        runTest {
            listings =
                """{"epg_listings":[
                {"title":"TsOpd3Mg8J+TuiE=","description":"","start_timestamp":"100","stop_timestamp":200,"has_archive":1},
                {"title":"UGxhaW4","description":"VGV4dA==","start_timestamp":300,"stop_timestamp":400,"has_archive":"1"},
                {"title":"Not encoded: 100%","start_timestamp":500,"stop_timestamp":600,"has_archive":1},
                {"title":"QQ==","start_timestamp":700,"stop_timestamp":800,"has_archive":0},
                {"title":"QQ==","start_timestamp":"soon","stop_timestamp":800,"has_archive":1}]}"""
            val found = providers.recordings(account, stream).orEmpty()
            assertEquals(listOf("Néws 📺!", "Plain", "Not encoded: 100%"), found.map { it.title })
            assertEquals(Programme("Plain", "Text", 300_000, 400_000), found[1])
        }

    @Test
    fun addressesRecordingsByTheServersClockInWinterAndSummer() =
        runTest {
            assertEquals(
                "http://tv.example/timeshift/user/p%2Fw/50/2026-11-29:20-30/7.ts",
                url("2026-11-29T19:30:00Z", "2026-11-29T20:20:00Z"),
            )
            // Past midnight there, and an hour further ahead.
            assertEquals(
                "http://tv.example/timeshift/user/p%2Fw/91/2026-07-02:00-05/7.m3u8",
                url("2026-07-01T22:05:00Z", "2026-07-01T23:35:30Z", StreamFormat.Hls),
            )
            zone = "America/New_York"
            assertEquals(
                "http://tv.example/timeshift/user/p%2Fw/60/2026-11-29:14-30/7.ts",
                url("2026-11-29T19:30:00Z", "2026-11-29T20:30:00Z"),
            )
        }

    @Test
    fun anUnknownServerClockIsTakenAsUtc() =
        runTest {
            listOf("", "Nowhere/Land").forEach {
                zone = it
                assertEquals(true, "2026-11-29:19-30" in url("2026-11-29T19:30:00Z", "2026-11-29T20:20:00Z"), it)
            }
        }

    @Test
    fun aPlaylistLeavesRecordingsToTheGuideAndAPortalHasNone() =
        runTest {
            val playlist = ProviderAccount.M3u("http://tv.example/list")
            assertEquals(null, providers.recordings(playlist, stream))
            val portal = ProviderAccount.Portal("http://tv.example/c/", "00:1A:79:00:00:01")
            assertEquals(emptyList(), providers.recordings(portal, stream))
            listOf(playlist, portal).forEach {
                assertFailsWith<ProviderException> {
                    providers.locate(it, stream, Programme("A", null, 0, 1), StreamFormat.MpegTs, 0)
                }
            }
        }
}
