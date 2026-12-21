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
    fun readsAShowsGenreFromTheList() =
        runTest {
            val shows =
                titles(
                    TitleKind.Show,
                    """[{"series_id":4,"name":"A","category_id":5,"genre":"Action & Adventure / Sci-Fi & Fantasy"},
                    {"series_id":5,"name":"B","category_id":5,"genre":""},{"series_id":6,"name":"C","category_id":5}]""",
                    category = null,
                )
            assertEquals(listOf("Action & Adventure / Sci-Fi & Fantasy", null, null), shows.map { it.genre })
        }

    @Test
    fun readsWhenTitlesWereAddedAsProvidersWriteIt() =
        runTest {
            // Seconds as text or a number, as a real provider sends them; zero, empty or nonsense says nothing.
            val movies =
                titles(
                    TitleKind.Movie,
                    """[{"stream_id":1,"name":"A","category_id":5,"added":"1764900000"},
                    {"stream_id":2,"name":"B","category_id":5,"added":1764900001},
                    {"stream_id":3,"name":"C","category_id":5,"added":"0"},{"stream_id":4,"name":"D","category_id":5,"added":""},
                    {"stream_id":5,"name":"E","category_id":5,"added":"soon"},{"stream_id":6,"name":"F","category_id":5}]""",
                )
            assertEquals(
                listOf(1_764_900_000_000, 1_764_900_001_000, null, null, null, null),
                movies.map { it.addedAtMillis },
            )
            val show =
                titles(
                    TitleKind.Show,
                    """[{"series_id":4,"name":"S","category_id":5,"last_modified":"1764900000"}]""",
                ).single()
            assertEquals(1_764_900_000_000, show.addedAtMillis)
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
    fun explainsAWebPageInPlaceOfMovieDetails() =
        runTest {
            assertFailsWith<ProviderException.WebPage> {
                providers("<!DOCTYPE html><html><body>Blocked</body></html>").details(account, TitleKind.Movie, 9)
            }
        }

    @Test
    fun readsBackdropsAndDirectors() =
        runTest {
            suspend fun details(info: String) = providers("""{"info":{$info}}""").details(account, TitleKind.Movie, 9)
            // Shapes seen on a real provider: a list whose first entry is empty or null, several, or one text.
            val shapes =
                mapOf(
                    """"backdrop_path":[null,"https://p/b.jpg"]""" to "https://p/b.jpg",
                    """"backdrop_path":["","https://p/b.jpg"]""" to "https://p/b.jpg",
                    """"backdrop_path":["https://p/1.jpg","https://p/2.jpg"]""" to "https://p/1.jpg",
                    """"backdrop_path":"http://p/b.jpg"""" to "http://p/b.jpg",
                    """"backdrop_path":[]""" to null,
                    """"backdrop_path":["/relative.jpg"]""" to null,
                )
            shapes.forEach { (info, expected) -> assertEquals(expected, details(info).backdropUrl, info) }
            assertEquals("A, B", details(""""director":" A, B """").director)
            assertEquals(null, details(""""director":" """").director)
        }

    @Test
    fun asksTmdbForScreenSizedBackdrops() =
        runTest {
            val original = """"backdrop_path":["https://image.tmdb.org/t/p/original/x.jpg"]"""
            val details = providers("""{"info":{$original}}""").details(account, TitleKind.Movie, 9)
            assertEquals("https://image.tmdb.org/t/p/w1280/x.jpg", details.backdropUrl)
            val elsewhere = """{"info":{"backdrop_path":["https://p/t/p/original/x.jpg"]}}"""
            assertEquals(
                "https://p/t/p/original/x.jpg",
                providers(elsewhere).details(account, TitleKind.Movie, 9).backdropUrl,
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
                "title":"NL - SHOW (2025) - S0${season}E0$number - Name $id","info":{"duration_secs":2852,
                "movie_image":"https://p/$id.jpg","plot":" "}}"""
            val first = "[${episode(2, 1, 2)},${episode(1, 1, 1)}]"
            val second = "[${episode(3, 2, 1)}]"
            val expected =
                listOf(
                    Season(
                        1,
                        listOf(1L, 2L).map { Episode(it, 1, it.toInt(), "Name $it", "mkv", 2852, "https://p/$it.jpg") },
                    ),
                    Season(2, listOf(Episode(3, 2, 1, "Name 3", "mkv", 2852, "https://p/3.jpg"))),
                )
            listOf("""{"2":$second,"1":$first}""", "[$first,$second]").forEach {
                val details = providers("""{"info":[],"episodes":$it}""").details(account, TitleKind.Show, 4)
                assertEquals(expected, details.seasons)
            }
            assertEquals(emptyList(), providers("""{"episodes":[]}""").details(account, TitleKind.Show, 4).seasons)
        }

    @Test
    fun readsAnEpisodePlotWhenThereIsOne() =
        runTest {
            val episode = """{"id":"1","episode_num":1,"season":1,"title":"A","info":{"plot":"It begins."}}"""
            val details = providers("""{"episodes":{"1":[$episode]}}""").details(account, TitleKind.Show, 4)
            assertEquals(
                "It begins.",
                details.seasons
                    .single()
                    .episodes
                    .single()
                    .plot,
            )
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
