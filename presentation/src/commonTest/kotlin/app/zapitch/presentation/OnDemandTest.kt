package app.zapitch.presentation

import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.Season
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.SavedTitleDetails
import app.zapitch.domain.usecase.GetTitleDetails
import app.zapitch.domain.usecase.LoadTitles
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.ondemand.TitleBrowserViewModel
import app.zapitch.presentation.ondemand.TitleDownloads
import app.zapitch.presentation.ondemand.TitleSearchScope
import app.zapitch.presentation.ondemand.TitleSearchViewModel
import app.zapitch.presentation.ondemand.TitleViewModel
import app.zapitch.presentation.ondemand.UpNext
import app.zapitch.presentation.ondemand.WatchViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds

internal class OnDemandTest : ViewModelTest() {
    private val world = FakeWorld()
    private val titles = FakeTitles()
    private val show = testTitle(5, TitleKind.Show)
    private val movie = testTitle(1)

    private fun <T> TestScope.watch(state: StateFlow<T>) {
        backgroundScope.launch { state.collect {} }
        runCurrent()
    }

    private suspend fun browser(): TitleBrowserViewModel {
        world.vault.save(testSource, testAccount)
        val load = LoadTitles(titles, titles, world.vault, world.clock)
        return TitleBrowserViewModel(TitleKind.Movie, setOf(testSource), titles, load)
    }

    @Test
    fun loadsOnlyTheCategoryBeingLookedAt() =
        test {
            val viewModel = browser()
            watch(viewModel.state)
            assertEquals(listOf("EN", "FR"), viewModel.state.value.groups)
            assertEquals(listOf("categories", "A"), titles.requested)
            viewModel.openCategory(titles.categories.value[1])
            runCurrent()
            viewModel.openGroup("FR")
            runCurrent()
            assertEquals(listOf("categories", "A", "B", "C"), titles.requested)
            assertEquals(1, viewModel.state.value.titles.size)
        }

    @Test
    fun recentListsAreNotLoadedAgain() =
        test {
            watch(browser().state)
            watch(browser().state)
            assertEquals(listOf("categories", "A"), titles.requested)
            world.now += 25L * 60 * 60 * 1000
            watch(browser().state)
            assertEquals(4, titles.requested.size)
        }

    @Test
    fun onlyDatesOfTheLast90DaysAreKept() =
        test {
            watch(browser().state)
            assertEquals(listOf(world.now - 90L * 24 * 60 * 60 * 1000), titles.datedAfter)
        }

    @Test
    fun browsingExplainsFailuresAndKeepsWhatItHas() =
        test {
            watch(browser().state)
            world.now += 25L * 60 * 60 * 1000
            titles.failure = ProviderException.Unreachable()
            val viewModel = browser()
            watch(viewModel.state)
            assertEquals(Operation.Failed(UiError.Unreachable), viewModel.state.value.loading)
            assertEquals(1, viewModel.state.value.titles.size)
        }

    private fun progress(
        episode: Long?,
        percent: Int,
        title: Title = show,
    ) = ContinueItem(
        PlayableKey(title.key, episode),
        title.name,
        null,
        progress = Progress(percent * 100_000L, 10_000_000),
    )

    private suspend fun details(title: Title): TitleViewModel {
        world.vault.save(testSource, testAccount)
        titles.titles.value = mapOf("A" to listOf(show, movie))
        titles.details = TitleDetails("Plot", seasons = if (title == show) testSeasons else emptyList())
        return TitleViewModel(
            title.key,
            titles,
            GetTitleDetails(titles, world.vault, titles, titles, world.clock),
            titles.findSimilar,
            titles,
            world.clock,
        )
    }

    @Test
    fun removingATitleFromHistoryStartsItAfresh() =
        test {
            val viewModel = details(show)
            titles.watched.value = listOf(progress(11, 100), progress(12, 50), progress(null, 50, movie))
            advanceUntilIdle()
            assertEquals(true, viewModel.state.value.inHistory)
            viewModel.removeFromHistory()
            advanceUntilIdle()
            assertEquals(false, viewModel.state.value.inHistory)
            assertNull(
                viewModel.state.value.target
                    ?.resumes,
            )
            assertEquals(listOf(movie.key), titles.watched.value.map { it.playable.title })
        }

    @Test
    fun aShowGoesOnWhereItWasLeft() =
        test {
            val viewModel = details(show)
            advanceUntilIdle()

            fun target() =
                viewModel.state.value.target
                    ?.episode
                    ?.id
            assertEquals(11L, target())
            titles.watched.value = listOf(progress(12, 40))
            advanceUntilIdle()
            assertEquals(12L, target())
            assertEquals(
                4_000_000L,
                viewModel.state.value.target
                    ?.resumes
                    ?.positionMillis,
            )
            titles.watched.value = listOf(progress(12, 99))
            advanceUntilIdle()
            assertEquals(21L, target())
            assertEquals(2, viewModel.state.value.season)
            titles.watched.value = listOf(progress(22, 99))
            advanceUntilIdle()
            assertEquals(11L, target())
        }

    @Test
    fun seasonsCanBeChosen() =
        test {
            val viewModel = details(show)
            advanceUntilIdle()
            viewModel.openSeason(2)
            advanceUntilIdle()
            assertEquals(
                listOf(21L, 22L),
                viewModel.state.value.episodes
                    .map { it.episode.id },
            )
        }

    @Test
    fun aMovieResumesUnlessBarelyStartedOrFinished() =
        test {
            val viewModel = details(movie)
            listOf(0 to null, 50 to 5_000_000L, 99 to null).forEach { (percent, expected) ->
                titles.watched.value = listOf(progress(null, percent, movie))
                advanceUntilIdle()
                assertEquals(
                    expected,
                    viewModel.state.value.target
                        ?.resumes
                        ?.positionMillis,
                )
            }
        }

    @Test
    fun myListToggles() =
        test {
            val viewModel = details(movie)
            advanceUntilIdle()
            viewModel.toggleMyList()
            advanceUntilIdle()
            assertEquals(true, viewModel.state.value.inMyList)
            viewModel.toggleMyList()
            advanceUntilIdle()
            assertEquals(false, viewModel.state.value.inMyList)
        }

    @Test
    fun similarTitlesShareTheGenreTheDetailsGaveOrElseTheCategory() =
        test {
            titles.sameThemes = (11L..16).map { testTitle(it) }
            titles.sameCategory = listOf(testTitle(8))
            val noGenre = details(movie)
            watch(noGenre.state)
            assertEquals(
                listOf(8L),
                noGenre.state.value.similar
                    .map { it.key.id },
            )

            titles.savedDetails.clear()
            titles.details = TitleDetails("Plot", genre = "Drama, Thriller")
            val viewModel =
                TitleViewModel(
                    movie.key,
                    titles,
                    GetTitleDetails(titles, world.vault, titles, titles, world.clock),
                    titles.findSimilar,
                    titles,
                    world.clock,
                )
            watch(viewModel.state)
            assertEquals("Drama, Thriller", titles.genres[movie.key])
            assertEquals(
                (11L..16).toList(),
                viewModel.state.value.similar
                    .map { it.key.id },
            )
        }

    @Test
    fun failedDetailsCanBeLoadedAgain() =
        test {
            titles.failure = ProviderException.Unreachable()
            val viewModel = details(movie)
            advanceUntilIdle()
            assertEquals(Operation.Failed(UiError.Unreachable), viewModel.state.value.loading)
            titles.failure = null
            viewModel.load()
            advanceUntilIdle()
            assertEquals(
                "Plot",
                viewModel.state.value.details
                    ?.plot,
            )
        }

    @Test
    fun aPageOpenedBeforeShowsAtOnceThenWhatChanged() =
        test {
            details(show)
            advanceUntilIdle()
            world.now += 2L * 60 * 60 * 1000
            titles.answering = 3_000.milliseconds
            val more = testSeasons + Season(3, listOf(Episode(31, 3, 1, "New", "mp4")))
            val viewModel = details(show)
            titles.details = TitleDetails("Plot", seasons = more)
            watch(viewModel.state)
            assertEquals(
                testSeasons,
                viewModel.state.value.details
                    ?.seasons,
            )
            assertEquals(Operation.Done, viewModel.state.value.loading)
            assertEquals(
                11L,
                viewModel.state.value.target
                    ?.episode
                    ?.id,
            )
            advanceTimeBy(3_100.milliseconds)
            assertEquals(
                more,
                viewModel.state.value.details
                    ?.seasons,
            )
            assertEquals(Operation.Done, viewModel.state.value.loading)
        }

    @Test
    fun recentDetailsAreNotAskedForAgain() =
        test {
            details(show)
            advanceUntilIdle()
            world.now += 30L * 60 * 1000
            val viewModel = details(show)
            titles.details = TitleDetails("Other")
            advanceUntilIdle()
            assertEquals(
                "Plot",
                viewModel.state.value.details
                    ?.plot,
            )
        }

    @Test
    fun whatWasSavedStaysWhenTheProviderFailsOrSaysNothing() =
        test {
            details(movie)
            advanceUntilIdle()
            listOf(ProviderException.Unreachable(), null).forEach { failure ->
                world.now += 30L * 24 * 60 * 60 * 1000
                titles.failure = failure
                val viewModel = details(movie)
                titles.details = TitleDetails()
                advanceUntilIdle()
                assertEquals(
                    "Plot",
                    viewModel.state.value.details
                        ?.plot,
                )
                assertEquals(Operation.Done, viewModel.state.value.loading)
            }
            assertEquals("Plot", titles.savedDetails[movie.key]?.details?.plot)
        }

    @Test
    fun anEpisodeNewerThanWhatWasSavedPlays() =
        test {
            details(show)
            advanceUntilIdle()
            val newest = Episode(31, 3, 1, "New", "mp4")
            titles.titles.value = mapOf("A" to listOf(show, movie))
            titles.details = TitleDetails("Plot", seasons = testSeasons + Season(3, listOf(newest)))
            val viewModel = watching(PlayableKey(show.key, 31))
            advanceUntilIdle()
            assertEquals(newest, viewModel.state.value.episode)
        }

    @Test
    fun thePlayerHasThePictureThatIsKnownWithoutAskingForIt() =
        test {
            assertNull(player(PlayableKey(movie.key)).state.value.pictureUrl)
            titles.savedDetails[movie.key] = SavedTitleDetails(TitleDetails("Plot", backdropUrl = "wide"), world.now)
            val known = player(PlayableKey(movie.key)).state.value
            assertEquals("wide", known.pictureUrl)
            assertEquals(movie.key to "Plot", known.title?.key to known.details?.plot)
        }

    private suspend fun TestScope.player(
        playable: PlayableKey,
        fromBeginning: Boolean = false,
        settings: FakeSettings = FakeSettings(),
    ): WatchViewModel {
        details(if (playable.title == show.key) show else movie)
        return watching(playable, fromBeginning, settings).also { advanceUntilIdle() }
    }

    private fun TestScope.watching(
        playable: PlayableKey,
        fromBeginning: Boolean = false,
        settings: FakeSettings = FakeSettings(),
    ) = WatchViewModel(
        playable,
        fromBeginning,
        titles,
        GetTitleDetails(titles, world.vault, titles, titles, world.clock),
        titles,
        world.vault,
        titles,
        world.clock,
        settings,
        backgroundScope,
    )

    @Test
    fun playsAMovieFromWhereItWasLeft() =
        test {
            titles.watched.value = listOf(progress(null, 50, movie))
            val viewModel = player(PlayableKey(movie.key))
            val state = viewModel.state.value
            assertEquals("Movie/1.mkv" to 5_000_000L, state.stream?.location?.url to state.startAtMillis)
            assertEquals(0, player(PlayableKey(movie.key), fromBeginning = true).state.value.startAtMillis)
        }

    @Test
    fun thePlayerKnowsTheSeasonsAndWhatWasWatched() =
        test {
            titles.watched.value = listOf(progress(11, 100), progress(12, 40))
            val viewModel = player(PlayableKey(show.key, 12))
            val state = viewModel.state.value
            assertEquals(listOf(1, 2), state.seasons.map { it.number })
            assertEquals(true, state.progress[11L]?.finished)
            assertEquals(true, state.progress[12L]?.started)
        }

    @Test
    fun anEpisodeChosenInThePlayerResumesWhereItWasLeft() =
        test {
            titles.watched.value = listOf(progress(21, 40), progress(22, 100))
            val viewModel = player(PlayableKey(show.key, 11))
            viewModel.play(
                viewModel.state.value.seasons[1]
                    .episodes[0],
            )
            advanceUntilIdle()
            assertEquals(
                21L,
                viewModel.state.value.episode
                    ?.id,
            )
            assertEquals(
                "Show/21.mp4" to 4_000_000L,
                viewModel.state.value.stream
                    ?.location
                    ?.url to viewModel.state.value.startAtMillis,
            )
            // A finished one starts again from the beginning.
            viewModel.play(
                viewModel.state.value.seasons[1]
                    .episodes[1],
            )
            advanceUntilIdle()
            assertEquals(0L, viewModel.state.value.startAtMillis)
            // The seasons and what was watched stay known across episodes.
            assertEquals(2, viewModel.state.value.seasons.size)
            assertEquals(
                true,
                viewModel.state.value.progress[22L]
                    ?.finished,
            )
        }

    @Test
    fun anEndedEpisodeGoesOnToTheNextAcrossSeasons() =
        test {
            val viewModel = player(PlayableKey(show.key, 12))
            viewModel.onProgress(9_000, 10_000)
            viewModel.onEnded()
            advanceUntilIdle()
            assertEquals(
                "Show/21.mp4",
                viewModel.state.value.stream
                    ?.location
                    ?.url,
            )
            assertEquals(true, titles.progress(PlayableKey(show.key, 12))?.finished)
            assertEquals(Progress(0, 0), titles.progress(PlayableKey(show.key, 21)))
        }

    @Test
    fun withoutAutoplayAnEndedEpisodeStopsThere() =
        test {
            val settings = FakeSettings().apply { update(settings.value.copy(autoplayNext = false)) }
            val viewModel = player(PlayableKey(show.key, 12), settings = settings)
            assertEquals(false, viewModel.state.value.autoplay)
            viewModel.onProgress(9_000, 10_000)
            viewModel.onEnded()
            // Recording is background work, which advancing until idle doesn't wait for.
            runCurrent()
            assertEquals(true, viewModel.state.value.finished)
            assertEquals(true, titles.progress(PlayableKey(show.key, 12))?.finished)
            // The show still goes on at the next episode when it's opened again.
            assertEquals(
                21L,
                viewModel.state.value.next
                    ?.id,
            )
        }

    @Test
    fun leavingAfterTheEndDoesNotUnfinishIt() =
        test {
            val viewModel = player(PlayableKey(show.key, 22))
            viewModel.onProgress(8_000, 10_000)
            viewModel.onEnded()
            // The player says where it was as it's left.
            viewModel.onProgress(8_000, 10_000)
            runCurrent()
            advanceUntilIdle()
            assertEquals(true, titles.progress(PlayableKey(show.key, 22))?.finished)
        }

    @Test
    fun theUpNextCountdownFollowsPlaybackFromWhenItWasOffered() =
        test {
            assertEquals(10_000, UpNext.countdownLeft(offeredAtMillis = 50_000, positionMillis = 50_000))
            assertEquals(3_500, UpNext.countdownLeft(offeredAtMillis = 50_000, positionMillis = 56_500))
            assertEquals(0, UpNext.countdownLeft(offeredAtMillis = 50_000, positionMillis = 70_000))
            // Seeking back before the offer doesn't make the wait longer than it was.
            assertEquals(10_000, UpNext.countdownLeft(offeredAtMillis = 50_000, positionMillis = 40_000))
        }

    @Test
    fun theLastEpisodeFinishes() =
        test {
            val viewModel = player(PlayableKey(show.key, 22))
            assertNull(viewModel.state.value.next)
            viewModel.onEnded()
            advanceUntilIdle()
            assertEquals(true, viewModel.state.value.finished)
        }

    @Test
    fun theNextEpisodeIsNamedAndOfferedNearTheEnd() =
        test {
            assertEquals(
                21L,
                player(PlayableKey(show.key, 12))
                    .state.value.next
                    ?.id,
            )
            val hour = 3_600_000L
            assertEquals(false, UpNext.isDue(0, hour))
            assertEquals(false, UpNext.isDue(hour - 46_000, hour))
            assertEquals(true, UpNext.isDue(hour - 45_000, hour))
            assertEquals(false, UpNext.isDue(0, 0))
            assertEquals(false, UpNext.isDue(50_000, 60_000))
        }

    @Test
    fun changingEpisodesDropsTheOldStreamFirst() =
        test {
            val viewModel = player(PlayableKey(show.key, 11))
            viewModel.next()
            assertNull(viewModel.state.value.stream)
        }

    @Test
    fun reloadingGoesOnWherePlaybackWas() =
        test {
            val viewModel = player(PlayableKey(movie.key))
            val first = viewModel.state.value.stream
            viewModel.onProgress(70_000, 100_000)
            viewModel.reload()
            advanceUntilIdle()
            assertEquals(70_000, viewModel.state.value.startAtMillis)
            assertNotEquals(first, viewModel.state.value.stream)
        }

    @Test
    fun unknownDurationsAreNotRecorded() =
        test {
            val viewModel = player(PlayableKey(movie.key))
            viewModel.onProgress(5_000, 0)
            advanceUntilIdle()
            assertEquals(emptyList(), titles.watched.value)
            viewModel.reload()
            advanceUntilIdle()
            assertEquals(5_000, viewModel.state.value.startAtMillis, "it still goes on where it was")
        }

    @Test
    fun aMissingTitleIsExplained() =
        test {
            val viewModel = player(PlayableKey(testTitle(99).key))
            assertEquals(UiError.UnexpectedResponse, viewModel.state.value.error)
        }

    private suspend fun TestScope.finder(): TitleSearchViewModel {
        world.vault.save(testSource, testAccount)
        titles.titles.value =
            mapOf(
                "A" to listOf(testTitle(1), testTitle(11), show),
                "B" to listOf(testTitle(12)),
            )
        val downloads = TitleDownloads(LoadTitles(titles, titles, world.vault, world.clock), backgroundScope)
        val category = TitleCategoryKey(testSource, TitleKind.Movie, "A")
        return TitleSearchViewModel(category.kind, category, setOf(testSource), titles, titles.findByTopic, downloads)
            .also { watch(it.state) }
    }

    @Test
    fun aSearchFromTheRowsLooksInEveryCategory() =
        test {
            finder()
            val downloads = TitleDownloads(LoadTitles(titles, titles, world.vault, world.clock), backgroundScope)
            val viewModel =
                TitleSearchViewModel(TitleKind.Movie, null, setOf(testSource), titles, titles.findByTopic, downloads)
            assertEquals(TitleSearchScope.All, viewModel.state.value.scope)
            watch(viewModel.state)
            viewModel.search("1")
            advanceUntilIdle()
            assertEquals(listOf(1L, 11L, 12L), viewModel.found())
        }

    @Test
    fun aGenresTitlesFollowTheFirstNamesInTheSameGrid() =
        test {
            val viewModel = finder()
            titles.titles.value = mapOf("A" to (1L..20L).map { testTitle(it).copy(name = "Comedy $it") })
            titles.ofTopic = listOf(testTitle(50), testTitle(1).copy(name = "Comedy 1"))
            viewModel.search("Comedy")
            advanceTimeBy(300.milliseconds)
            assertEquals((1L..14L) + 50L + (15L..20L), viewModel.found())
        }

    private fun TitleSearchViewModel.found() = state.value.titles.map { it.key.id }

    @Test
    fun searchesACategoryByWordsInAnyOrderThenEverythingOfThatKind() =
        test {
            val viewModel = finder()
            assertEquals(emptyList(), viewModel.found())
            viewModel.search("1 TITLE")
            runCurrent()
            assertEquals(false, viewModel.state.value.foundNothing)
            advanceTimeBy(300.milliseconds)
            assertEquals(listOf(1L, 11L), viewModel.found())
            viewModel.search("Title 1")
            viewModel.searchIn(TitleSearchScope.All)
            advanceTimeBy(300.milliseconds)
            assertEquals(listOf(1L, 11L, 12L), viewModel.found())
            viewModel.search("nothing like it")
            advanceTimeBy(300.milliseconds)
            assertEquals(true, viewModel.state.value.foundNothing)
        }

    @Test
    fun newWordsClearWhatWasFoundAndSayASearchIsRunningUntilItEnds() =
        test {
            val viewModel = finder()
            viewModel.search("Title 1")
            advanceTimeBy(300.milliseconds)
            assertEquals(listOf(1L, 11L), viewModel.found())
            viewModel.search("Title 12")
            runCurrent()
            assertEquals(true, viewModel.state.value.searching)
            assertEquals(emptyList(), viewModel.found())
            assertEquals(false, viewModel.state.value.foundNothing)
            advanceTimeBy(300.milliseconds)
            assertEquals(false, viewModel.state.value.searching)
            viewModel.searchIn(TitleSearchScope.All)
            runCurrent()
            // Looking somewhere else is a new search too.
            assertEquals(true, viewModel.state.value.searching)
            advanceTimeBy(300.milliseconds)
            assertEquals(listOf(12L), viewModel.found())
        }

    @Test
    fun downloadsOnlyItsKindOnceAndOutlivesTheScreen() =
        test {
            val viewModel = finder()
            assertEquals(false, viewModel.state.value.hasEverything)
            viewModel.download()
            viewModel.download()
            viewModel.viewModelScope.cancel()
            runCurrent()
            assertEquals(1, titles.requested.count { it == "everything" })
            assertEquals(true, titles.complete.value)
        }
}
