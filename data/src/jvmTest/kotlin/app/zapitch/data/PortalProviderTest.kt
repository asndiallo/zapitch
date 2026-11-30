package app.zapitch.data

import app.zapitch.data.provider.Providers
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamSpec
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PortalProviderTest {
    private val account = ProviderAccount.Portal("http://tv.example/stalker_portal/server/load.php", MAC)
    private val stream = StreamSpec("ffmpeg http://localhost/ch/5")
    private var validToken = "t1"
    private var handshakes = 0
    private var profile = """{"js":{"id":7,"blocked":"0"}}"""

    private val providers =
        Providers(
            HttpClient(
                MockEngine { request ->
                    val action = request.url.parameters["action"]
                    val authorized = request.headers[HttpHeaders.Authorization] == "Bearer $validToken"
                    when {
                        request.url.encodedPath != "/stalker_portal/server/load.php" -> {
                            respond("", HttpStatusCode.NotFound)
                        }

                        MAC !in request.headers["Cookie"].orEmpty() -> {
                            respond("no mac")
                        }

                        action == "handshake" -> {
                            handshakes++
                            respond("""{"js":{"token":"$validToken"}}""")
                        }

                        !authorized -> {
                            respond("Authorization failed.")
                        }

                        action == "get_profile" -> {
                            respond(profile)
                        }

                        action == "get_genres" -> {
                            respond("""{"js":[{"id":"*","title":"All"},{"id":"1","title":"US| SPORTS"}]}""")
                        }

                        action == "get_epg_info" -> {
                            respond(
                                """{"js":{"data":{"5":[{"name":"News","descr":"","start_timestamp":100,
                                "stop_timestamp":"200"},{"name":"No time"}],"6":[]}}}""",
                            )
                        }

                        action == "create_link" -> {
                            val id = request.url.parameters["cmd"]?.substringAfterLast('/')
                            respond("""{"js":{"cmd":"ffmpeg http://s/$id?play_token=x"}}""")
                        }

                        else -> {
                            respond(
                                """{"js":{"total_items":1,"data":[{"id":"5","name":"A","tv_genre_id":1,
                                "cmd":"ffmpeg http://localhost/ch/5"},{"id":"6","name":"No command"}]}}""",
                            )
                        }
                    }
                },
            ),
            Dispatchers.Unconfined,
        )

    @Test
    fun findsTheEndpointFromThePageAddress() =
        runTest {
            val entered = ProviderAccount.Portal("http://tv.example/stalker_portal/c/", "00-1a-79-aa-bb-cc")
            assertEquals(account, providers.authenticate(entered))
        }

    @Test
    fun loadsChannelsAndGenres() =
        runTest {
            val channels = mutableListOf<CatalogChannel>()
            val categories = providers.load(account) { channels += it }
            assertEquals(listOf(CatalogChannel(5, listOf("1"), "A", guideId = "5", stream = stream)), channels)
            assertEquals(listOf("US"), categories.map { it.group })
        }

    @Test
    fun readsTheGuideByChannel() =
        runTest {
            val found = mutableListOf<CatalogProgramme>()
            providers.guide(account) { found += it }
            assertEquals(listOf(CatalogProgramme("5", Programme("News", null, 100_000, 200_000))), found)
        }

    @Test
    fun createsAPlayableLink() =
        runTest {
            assertEquals("http://s/5?play_token=x", providers.locate(account, stream, StreamFormat.MpegTs).url)
        }

    @Test
    fun reusesTheSessionAndRenewsItWhenItExpires() =
        runTest {
            repeat(3) { providers.locate(account, stream, StreamFormat.MpegTs).url }
            assertEquals(1, handshakes)
            validToken = "t2"
            assertTrue(providers.locate(account, stream, StreamFormat.MpegTs).url.isNotEmpty())
            assertEquals(2, handshakes)
        }

    @Test
    fun reportsUnknownAndBlockedBoxes() =
        runTest {
            profile = """{"js":{"id":null}}"""
            assertFailsWith<ProviderException.InvalidLogin> { providers.authenticate(account) }
            profile = """{"js":{"id":7,"blocked":"1"}}"""
            assertFailsWith<ProviderException.Inactive> { providers.authenticate(account) }
        }

    private companion object {
        const val MAC = "00:1A:79:AA:BB:CC"
    }
}
