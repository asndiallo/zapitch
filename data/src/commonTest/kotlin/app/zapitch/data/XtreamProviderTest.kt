package app.zapitch.data

import app.zapitch.data.provider.Providers
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamSpec
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class XtreamProviderTest {
    private val account = ProviderAccount.Xtream("http://tv.example", "user", "s3cret")

    private fun source(
        body: String = ACTIVE,
        status: HttpStatusCode = HttpStatusCode.OK,
        failingScheme: String? = null,
    ) = Providers(
        HttpClient(
            MockEngine { request ->
                if (request.url.protocol.name == failingScheme) throw IOException("failed: ${request.url}")
                val categories = request.url.parameters["action"] == "get_live_categories"
                respond(if (categories) CATEGORIES else body, status)
            },
        ),
        Dispatchers.Unconfined,
    )

    private suspend fun channels(body: String) = buildList<CatalogChannel> { source(body).load(account) { addAll(it) } }

    @Test
    fun fallsBackToHttpWhenNoSchemeIsGiven() =
        runTest {
            val verified = source(failingScheme = "https").authenticate(account.copy(baseUrl = "tv.example"))
            assertEquals(account, verified)
        }

    @Test
    fun neverDowngradesAnExplicitHttpsAddress() =
        runTest {
            assertFailsWith<ProviderException.Unreachable> {
                source(failingScheme = "https").authenticate(account.copy(baseUrl = "https://tv.example"))
            }
        }

    @Test
    fun reportsRejectedLogins() =
        runTest {
            assertFailsWith<ProviderException.InvalidLogin> {
                source("""{"user_info":{"auth":0}}""").authenticate(account)
            }
            assertFailsWith<ProviderException.InvalidLogin> {
                source("", HttpStatusCode.Forbidden).authenticate(account)
            }
        }

    @Test
    fun reportsExpiredAccounts() =
        runTest {
            assertFailsWith<ProviderException.Inactive> {
                source("""{"user_info":{"auth":"1","status":"Expired"}}""").authenticate(account)
            }
        }

    @Test
    fun reportsUnreadableResponses() =
        runTest {
            listOf("", "[]", "{}", "<xml/>").forEach { body ->
                assertFailsWith<ProviderException.UnexpectedResponse>(body) { source(body).authenticate(account) }
            }
        }

    @Test
    fun explainsAWebPageSentInPlaceOfData() =
        runTest {
            // Routers and network filters answer for a blocked server with their own page, and a 200.
            listOf(BLOCK_PAGE, "\uFEFF\n  <HTML><body>Blocked</body></HTML>", "<html>").forEach { body ->
                assertFailsWith<ProviderException.WebPage>(body) { source(body).authenticate(account) }
            }
        }

    @Test
    fun transportErrorsNeverExposeTheLogin() =
        runTest {
            val error =
                assertFailsWith<ProviderException> {
                    source(failingScheme = "http").authenticate(account)
                }
            assertFalse("s3cret" in error.stackTraceToString())
        }

    @Test
    fun readsFieldsOfAnyType() =
        runTest {
            val channel =
                channels(
                    """[{"stream_id":"2","name":" ESPN ","category_id":20,"stream_icon":null,
                    "epg_channel_id":"espn","tv_archive":1,"tv_archive_duration":"3","extra":{"a":[1]}}]""",
                ).single()
            assertEquals(CatalogChannel(2, listOf("20"), "ESPN", null, "espn", 3, StreamSpec("2")), channel)
        }

    @Test
    fun skipsHeadingsAndUnusableEntries() =
        runTest {
            val names =
                channels(
                    """[{"stream_id":1,"name":"##### SPORTS #####"},{"stream_id":"x","name":"No id"},
                    {"stream_id":2,"name":" "},{"stream_id":3,"name":"Kept"}]""",
                ).map { it.name }
            assertEquals(listOf("Kept"), names)
        }

    @Test
    fun reportsTruncatedLists() =
        runTest {
            assertFailsWith<ProviderException> { channels("""[{"stream_id":1,"name":"A"},{"stream_id":""") }
        }

    @Test
    fun readsCategories() =
        runTest {
            val category = source("[]").load(account) {}.single()
            assertEquals("US", category.group)
            assertEquals("10", category.id)
        }

    @Test
    fun escapesLoginsInStreamUrls() =
        runTest {
            assertEquals(
                "http://tv.example/live/user%20name/p%2Fw/7.m3u8",
                source()
                    .locate(
                        account.copy(username = "user name", password = "p/w"),
                        StreamSpec("7"),
                        StreamFormat.Hls,
                    ).url,
            )
        }

    private companion object {
        const val ACTIVE = """{"user_info":{"auth":1,"status":"Active"}}"""
        const val CATEGORIES = """[{"category_id":10,"category_name":"US| SPORTS"}]"""

        /** The shape of a home router's block page, as one sent it for a provider it called phishing. */
        const val BLOCK_PAGE = """<!doctype html>
<html style="height:100%">
<head><script type="text/javascript">var reason=["phishing"];</script></head>
<body><iframe src="" id="frame"></iframe></body>
</html>"""
    }
}
