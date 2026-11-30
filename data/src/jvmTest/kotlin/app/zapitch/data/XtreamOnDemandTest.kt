package app.zapitch.data

import app.zapitch.data.provider.Providers
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.Season
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKind
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.Url
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class XtreamOnDemandTest {
    private val account = ProviderAccount.Xtream("http://tv.example", "user name", "p/w")
    private val requests = mutableListOf<Url>()

    private fun providers(body: String) =
        Providers(
            HttpClient(
                MockEngine { request ->
                    requests += request.url
                    respond(body)
                },
            ),
            Dispatchers.Unconfined,
        )

    private suspend fun titles(
        kind: TitleKind,
        body: String,
        category: String? = "5",
    ) = buildList<CatalogTitle> { providers(body).titles(account, kind, category) { addAll(it) } }

    @Test
    fun readsMoviesWithMessyFields() =
        runTest {
            val movie =
                titles(
                    TitleKind.Movie,
                    """[{"stream_id":"9","name":"EN - Elio 4K (2025)","stream_icon":"http://p/1.jpg","rating":6.9,
                    "category_id":"5","category_ids":[5,7],"container_extension":"mkv","tmdb":null},
                    {"stream_id":null,"name":"Broken"},{"stream_id":10,"name":" "}]""",
                ).single()
            assertEquals(
                CatalogTitle(9, listOf("5", "7"), "Elio", "http://p/1.jpg", 2025, 6.9, "4K", "mkv"),
                movie,
            )
            assertEquals(
                "get_vod_streams" to "5",
                requests.last().let {
                    it.parameters["action"] to
                        it.parameters["category_id"]
                },
            )
        }

    @Test
    fun readsShowsAndTakesTheYearFromTheReleaseDate() =
        runTest {
            val show =
                titles(
                    TitleKind.Show,
                    """[{"series_id":4,"name":"NL - UTOPIA","cover":"","rating":"0","category_id":5,
                    "category_ids":null,"releaseDate":"2014-01-16"}]""",
                    category = null,
                ).single()
            assertEquals(CatalogTitle(4, listOf("5"), "UTOPIA", null, 2014, null), show)
            assertEquals(null, requests.last().parameters["category_id"])
        }

    @Test
    fun readsMovieDetails() =
        runTest {
            val body =
                """{"info":{"plot":"","description":"A plot","genre":"Drama","actors":"A, B",
                "duration_secs":"4508"}}"""
            assertEquals(
                TitleDetails("A plot", "Drama", "A, B", 4508),
                providers(body).details(account, TitleKind.Movie, 9),
            )
        }

    @Test
    fun missingDetailsAreEmptyNotAnError() =
        runTest {
            listOf("""{"info":[]}""", """{"info":null,"movie_data":[]}""", "{}").forEach {
                assertEquals(TitleDetails(), providers(it).details(account, TitleKind.Movie, 9), it)
            }
        }

    @Test
    fun readsEpisodesInBothShapesAndInOrder() =
        runTest {
            fun episode(
                id: Int,
                season: Int,
                number: Int,
            ) = """{"id":"$id","episode_num":$number,"season":$season,"container_extension":"mkv",
                "title":"NL - SHOW (2025) - S0${season}E0$number - Name $id","info":{"duration_secs":2852}}"""
            val first = "[${episode(2, 1, 2)},${episode(1, 1, 1)}]"
            val second = "[${episode(3, 2, 1)}]"
            val expected =
                listOf(
                    Season(1, listOf(1L, 2L).map { Episode(it, 1, it.toInt(), "Name $it", "mkv", 2852) }),
                    Season(2, listOf(Episode(3, 2, 1, "Name 3", "mkv", 2852))),
                )
            listOf("""{"2":$second,"1":$first}""", "[$first,$second]").forEach {
                val details = providers("""{"info":[],"episodes":$it}""").details(account, TitleKind.Show, 4)
                assertEquals(expected, details.seasons)
            }
            assertEquals(emptyList(), providers("""{"episodes":[]}""").details(account, TitleKind.Show, 4).seasons)
        }

    @Test
    fun locatesFilesAndEscapesLogins() =
        runTest {
            val movie = providers("").locate(account, TitleKind.Movie, 9, "mkv")
            assertEquals("http://tv.example/movie/user%20name/p%2Fw/9.mkv", movie.url)
            val episode = providers("").locate(account, TitleKind.Show, 3, "")
            assertEquals("http://tv.example/series/user%20name/p%2Fw/3.mp4", episode.url)
        }

    @Test
    fun otherProvidersHaveNoMoviesYet() =
        runTest {
            val playlist = ProviderAccount.M3u("http://l")
            assertEquals(emptyList(), providers("").titleCategories(playlist, TitleKind.Movie))
            assertFailsWith<ProviderException> { providers("").details(playlist, TitleKind.Movie, 1) }
        }
}
