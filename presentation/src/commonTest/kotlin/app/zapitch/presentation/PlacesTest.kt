package app.zapitch.presentation

import app.zapitch.domain.model.Category
import app.zapitch.domain.model.CategoryKey
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.EventTime
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProgrammeMatch
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.Section
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.TimePrecision
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.sports.FixtureBoard
import app.zapitch.domain.usecase.GetTitleDetails
import app.zapitch.domain.usecase.LoadTitles
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.browse.ChannelBrowserViewModel
import app.zapitch.presentation.browse.ChannelSearchViewModel
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.home.HomeUiState
import app.zapitch.presentation.home.HomeViewModel
import app.zapitch.presentation.library.LibraryShelf
import app.zapitch.presentation.library.LibraryViewModel
import app.zapitch.presentation.ondemand.TitleDownloads
import app.zapitch.presentation.ondemand.TitleLook
import app.zapitch.presentation.search.ProgrammeFinder
import app.zapitch.presentation.search.SearchUiState
import app.zapitch.presentation.search.SearchViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

internal class PlacesTest : ViewModelTest() {
    private val world = FakeWorld((1L..3L).map(::testChannel))
    private val catalog = world.catalog
    private val follows = FakeFollows()
    private val titles = FakeTitles()
    private val board = FixtureBoard(TimeZone.UTC)
    private val toggle = ToggleFavorite(catalog)
    private val profile = Profile(ProfileId(1), "Me", ProfileColor.Lime, setOf(testSource))
    private val fixtures: MutableStateFlow<List<Fixture>> by lazy {
        MutableStateFlow(
            listOf(
                fixture("1", "Leeds", "Everton", -30, Sport.Soccer),
                fixture("2", "Manchester City", "Arsenal", -10, Sport.Soccer),
                fixture("3", "Bulls", "Heat", 30, Sport.Basketball),
                fixture("4", "Arsenal", "Villa", -60 * 24, Sport.Soccer),
            ),
        )
    }

    private fun fixture(
        id: String,
        home: String,
        away: String,
        inMinutes: Int,
        sport: Sport,
    ) = Fixture(
        id,
        "$home – $away",
        listOf(home, away),
        sport,
        EventTime(world.now + inMinutes * 60_000L, TimePrecision.Exact),
        listOf(testChannel(id.toLong())),
    )

    private fun <T> TestScope.watch(state: StateFlow<T>) {
        backgroundScope.launch { state.collect {} }
        runCurrent()
    }

    private fun home(events: Flow<List<Fixture>> = fixtures) =
        HomeViewModel(
            world.observeStations,
            catalog,
            events,
            follows,
            board,
            world.clock,
            toggle,
            titles,
            { world.refreshSources.stale(profile.sources) },
            world.guideNow,
            world.reminders,
            titles,
            GetTitleDetails(titles, world.vault, titles, titles, world.clock),
            titles.suggest,
        )

    private suspend fun addSource(refreshedAt: Long) {
        world.sources.create("S")
        world.vault.save(testSource, testAccount)
        world.sources.all.value =
            world.sources.all.value
                .map { it.copy(refreshedAtEpochMillis = refreshedAt) }
    }

    @Test
    fun homeAsksOnlyAboutTheTitleSomeoneStoppedOnAndShowsItsPictureFirst() =
        test {
            world.vault.save(testSource, testAccount)
            titles.details = TitleDetails("Plot", backdropUrl = "wide")
            titles.answering = 1.seconds
            val viewModel = home()
            val seen = mutableListOf<TitleLook?>()
            backgroundScope.launch { viewModel.look.collect { seen += it } }
            runCurrent()
            viewModel.look(testTitle(1).key)
            advanceTimeBy(100)
            viewModel.look(testTitle(2).key, "known")
            advanceTimeBy(1_500)
            val (first, second) = seen.filterNotNull()
            assertEquals(listOf(testTitle(2).key), seen.mapNotNull { it?.key }.distinct())
            assertEquals("known" to null, first.pictureUrl to first.details)
            assertEquals("wide" to "Plot", second.pictureUrl to second.details?.plot)
            assertEquals(1, titles.requested.count { it == "details" })
            assertEquals(mapOf(testTitle(2).key to "wide"), titles.pictures.toMap())
            viewModel.look(null)
            runCurrent()
            assertEquals(null, viewModel.look.value)
        }

    @Test
    fun homeShowsYourTeamsFirstThenRecentAndFavorites() =
        test {
            follows.state.value = Follows(teams = setOf("Arsenal"), sports = setOf(Sport.Soccer))
            catalog.setFavorite(testKey(2), true)
            catalog.markWatched(testKey(3), 1)
            val viewModel = home()
            watch(viewModel.state)
            val state = viewModel.state.value
            assertEquals(listOf("2", "1"), state.events.map { it.id })
            assertEquals(listOf(testKey(3)), state.recent.map { it.station.preferred.key })
            assertEquals(listOf(testKey(2)), state.favorites.map { it.station.preferred.key })
        }

    @Test
    fun homeListsRemindersUntilTheirProgrammeEnds() =
        test {
            val ended = Reminder(testKey(1), "Channel 1", "Over", world.now - 200, world.now - 100)
            val on = Reminder(testKey(2), "Channel 2", "On", world.now - 100, world.now + 100)
            val later = Reminder(testKey(3), "Channel 3", "Later", world.now + 100, world.now + 200)
            listOf(later, ended, on).forEach { world.reminders.add(it) }
            val viewModel = home()
            watch(viewModel.state)
            assertEquals(
                listOf("On", "Later"),
                viewModel.state.value.reminders
                    .map { it.title },
            )
            assertEquals(false, viewModel.state.value.isEmpty)
        }

    @Test
    fun homeListsMyList() =
        test {
            titles.setInMyList(testTitle(1), kept = true, atEpochMillis = 1)
            val viewModel = home()
            watch(viewModel.state)
            assertEquals(
                listOf(1L),
                viewModel.state.value.myList
                    .map { it.key.id },
            )
            assertEquals(false, viewModel.state.value.isEmpty)
        }

    @Test
    fun homeListsWhatWasAddedLately() =
        test {
            titles.newest.value = (1L..25L).map { testTitle(it) }
            val viewModel = home()
            watch(viewModel.state)
            assertEquals(
                (1L..20L).toList(),
                viewModel.state.value.newest
                    .map { it.key.id },
            )
            assertEquals(false, viewModel.state.value.isEmpty)
        }

    @Test
    fun homeIsEmptyForSomeoneNew() =
        test {
            val viewModel = home()
            watch(viewModel.state)
            assertEquals(true, viewModel.state.value.loaded && viewModel.state.value.isEmpty)
        }

    @Test
    fun homeWaitsUntilItHasReadAndWhileAnEmptyOnesChannelsDownload() =
        test {
            assertEquals(true, HomeUiState().waiting)
            addSource(refreshedAt = world.now - 7 * 60 * 60 * 1000)
            world.provider.loading = 1.seconds
            val viewModel = home()
            watch(viewModel.state)
            runCurrent()
            assertEquals(true, viewModel.state.value.loaded)
            assertEquals(Operation.Running, viewModel.state.value.refresh)
            // Not the welcome to someone new: channels are on their way.
            assertEquals(true, viewModel.state.value.waiting)
            advanceTimeBy(1_001)
            assertEquals(false, viewModel.state.value.waiting)
        }

    @Test
    fun aRefreshDoesNotHideWhatHomeAlreadyHas() =
        test {
            catalog.setFavorite(testKey(2), true)
            addSource(refreshedAt = world.now - 7 * 60 * 60 * 1000)
            world.provider.loading = 1.seconds
            val viewModel = home()
            watch(viewModel.state)
            runCurrent()
            assertEquals(Operation.Running, viewModel.state.value.refresh)
            assertEquals(false, viewModel.state.value.waiting)
        }

    @Test
    fun homeDoesNotWaitForEvents() =
        test {
            catalog.setFavorite(testKey(2), true)
            val viewModel = home(events = flow { kotlinx.coroutines.awaitCancellation() })
            watch(viewModel.state)
            assertEquals(1, viewModel.state.value.favorites.size)
        }

    @Test
    fun homeRefreshesOldListsOnlyAndSaysWhenItCannot() =
        test {
            addSource(refreshedAt = world.now - 60_000)
            watch(home().state)
            assertEquals(0, world.provider.loads)
            world.now += 7 * 60 * 60 * 1000
            world.provider.failure = ProviderException.Unreachable()
            val viewModel = home()
            watch(viewModel.state)
            assertEquals(1, world.provider.loads)
            assertEquals(Operation.Failed(UiError.Unreachable), viewModel.state.value.refresh)
        }

    @Test
    fun aFavoriteInAnyQualityIsRemovedInAll() =
        test {
            val grouped = FakeWorld(testStation("TF1", 1, 2))
            listOf(1L, 2L).forEach { grouped.catalog.setFavorite(testKey(it), true) }
            val viewModel =
                LibraryViewModel(
                    grouped.observeStations,
                    grouped.catalog,
                    titles,
                    ToggleFavorite(grouped.catalog),
                    grouped.guideNow,
                )
            watch(viewModel.state)
            val item =
                viewModel.state.value.stations
                    .single()
            assertEquals(true, item.favorite)
            viewModel.toggle(item.station)
            runCurrent()
            assertEquals(0, viewModel.state.value.stations.size)
        }

    @Test
    fun favoritesAreNumberedInTheirOrderAndMoveOneStepAtATime() =
        test {
            catalog.setFavorite(testKey(3), true)
            catalog.setFavorite(testKey(1), true)
            val viewModel = LibraryViewModel(world.observeStations, catalog, titles, toggle, world.guideNow)
            watch(viewModel.state)

            fun numbered() =
                viewModel.state.value.stations
                    .map { it.number to it.station.preferred.key.id }
            assertEquals(listOf(1 to 3L, 2 to 1L), numbered())
            viewModel.move(
                viewModel.state.value.stations[1]
                    .station,
                up = true,
            )
            runCurrent()
            assertEquals(listOf(1 to 1L, 2 to 3L), numbered())
            // Nothing above the first.
            viewModel.move(
                viewModel.state.value.stations[0]
                    .station,
                up = true,
            )
            runCurrent()
            assertEquals(listOf(1 to 1L, 2 to 3L), numbered())
        }

    @Test
    fun searchingFavoritesKeepsTheirNumbersAndOrder() =
        test {
            listOf(3L, 1L).forEach { catalog.setFavorite(testKey(it), true) }
            val viewModel = LibraryViewModel(world.observeStations, catalog, titles, toggle, world.guideNow)
            watch(viewModel.state)
            val second = viewModel.state.value.stations[1]
            viewModel.search(" ${second.station.name.uppercase()} ")
            runCurrent()
            assertEquals(listOf(second), viewModel.state.value.stations)
            viewModel.move(second.station, up = true)
            viewModel.search("")
            runCurrent()
            assertEquals(
                listOf(3L, 1L),
                viewModel.state.value.stations
                    .map { it.station.preferred.key.id },
            )
        }

    @Test
    fun theLibraryIsSearchedDespiteAccentsSpacesAndTypos() =
        test {
            val names = listOf("Amélie", "Spider-Man", "Squid Game", "Squib Game")
            names.forEachIndexed { index, name ->
                titles.setInMyList(testTitle(index + 1L).copy(name = name), kept = true, atEpochMillis = index.toLong())
            }
            val viewModel = LibraryViewModel(world.observeStations, catalog, titles, toggle, world.guideNow)
            watch(viewModel.state)
            viewModel.open(LibraryShelf.MyList)
            runCurrent()

            fun found(text: String): Set<String> {
                viewModel.search(text)
                runCurrent()
                return viewModel.state.value.titles
                    .map { it.name }
                    .toSet()
            }
            assertEquals(setOf("Amélie"), found("amelie"))
            assertEquals(setOf("Spider-Man"), found("spiderman"))
            assertEquals(setOf("Squid Game"), found("squid"), "nothing by mistake when something has the word")
            assertEquals(setOf("Squid Game", "Squib Game"), found("squid gmae"))
            assertEquals(emptySet(), found("western"))
            assertEquals(names.toSet(), found(""))
        }

    @Test
    fun channelsAreFoundByNameAndFavoritesMarked() =
        test {
            val viewModel = ChannelSearchViewModel(world.observeStations, catalog, toggle, world.guideNow)
            watch(viewModel.state)
            val name = testChannel(1).name
            viewModel.search(name)
            runCurrent()
            assertEquals(true, viewModel.state.value.searching)
            advanceTimeBy(300)
            val found =
                viewModel.state.value.stations
                    .single { it.station.name == name }
            assertEquals(false, found.favorite)
            viewModel.toggle(found.station)
            runCurrent()
            assertEquals(
                true,
                viewModel.state.value.stations
                    .single { it.station.name == name }
                    .favorite,
            )
            viewModel.search("nothing has this name")
            advanceTimeBy(300)
            assertEquals(true, viewModel.state.value.foundNothing)
        }

    @Test
    fun myListShowsOneKindAndStepsThroughOrdersKeptForTheProfile() =
        test {
            val film = testTitle(1).let { it.copy(key = it.key.copy(kind = TitleKind.Movie), name = "B film") }
            val show = testTitle(2).let { it.copy(key = it.key.copy(kind = TitleKind.Show), name = "A show") }
            titles.kept.value = listOf(film, show)
            val viewModel = LibraryViewModel(world.observeStations, catalog, titles, toggle, world.guideNow)
            watch(viewModel.state)
            viewModel.open(LibraryShelf.MyList)
            runCurrent()
            assertEquals(listOf(film, show), viewModel.state.value.titles)
            viewModel.showOnly(TitleKind.Show)
            runCurrent()
            assertEquals(listOf(show), viewModel.state.value.titles)
            assertEquals(TitleKind.Show, viewModel.state.value.kind)
            viewModel.showOnly(null)
            viewModel.nextOrder()
            runCurrent()
            assertEquals(MyListOrder.Name, titles.order.value)
            assertEquals(listOf(show, film), viewModel.state.value.titles)
            repeat(3) {
                viewModel.nextOrder()
                runCurrent()
            }
            // Round to the first again.
            assertEquals(MyListOrder.Added, viewModel.state.value.order)
        }

    @Test
    fun libraryHasAShelfForEachKind() =
        test {
            catalog.setFavorite(testKey(2), true)
            catalog.markWatched(testKey(3), 1)
            val viewModel = LibraryViewModel(world.observeStations, catalog, titles, toggle, world.guideNow)
            watch(viewModel.state)
            assertEquals(
                listOf(true),
                viewModel.state.value.stations
                    .map { it.favorite },
            )
            titles.kept.value = listOf(testTitle(7))
            viewModel.open(LibraryShelf.MyList)
            runCurrent()
            assertEquals(listOf(testTitle(7)), viewModel.state.value.titles)
            viewModel.open(LibraryShelf.History)
            runCurrent()
            assertEquals(
                listOf(false),
                viewModel.state.value.stations
                    .map { it.favorite },
            )
        }

    @Test
    fun historyIsRemovedOneByOneOrAllAtOnce() =
        test {
            val grouped = FakeWorld(testStation("News", 1, 2) + testChannel(3))
            listOf(1L, 2L, 3L).forEach { grouped.catalog.markWatched(testKey(it), it) }
            val items = listOf(5L, 6L).map(::watchedItem)
            titles.watched.value = items
            val viewModel =
                LibraryViewModel(
                    grouped.observeStations,
                    grouped.catalog,
                    titles,
                    ToggleFavorite(grouped.catalog),
                    grouped.guideNow,
                )
            watch(viewModel.state)
            viewModel.open(LibraryShelf.History)
            runCurrent()
            assertEquals(items, viewModel.state.value.watched)
            viewModel.forget(
                viewModel.state.value.stations
                    .first { "News" in it.station.name }
                    .station,
            )
            viewModel.forget(items.first().playable.title)
            runCurrent()
            assertEquals(listOf(3L), grouped.catalog.watched)
            assertEquals(items.drop(1), viewModel.state.value.watched)
            viewModel.clearHistory()
            runCurrent()
            assertEquals(true, viewModel.state.value.isEmpty)
        }

    private fun watchedItem(id: Long) =
        ContinueItem(PlayableKey(testTitle(id).key), "Title $id", null, progress = Progress(50_000, 100_000))

    private fun category(
        id: String,
        group: String,
        section: Section = Section.LiveTv,
    ) = Category(CategoryKey(testSource, id), "$group $id", group, section)

    private fun browser(section: Section = Section.LiveTv) =
        ChannelBrowserViewModel(section, catalog, world.observeStations, catalog, toggle, world.guideNow)

    @Test
    fun browsingGoesFromCountryToCategoryToChannels() =
        test {
            catalog.categories.value =
                listOf(
                    category("10", "US"),
                    category("11", "US"),
                    category("20", "UK"),
                    category("30", "US", Section.Sports),
                )
            val viewModel = browser()
            watch(viewModel.state)
            assertEquals(listOf("US", "UK"), viewModel.state.value.groups)
            assertEquals(
                listOf("10", "11"),
                viewModel.state.value.categories
                    .map { it.key.id },
            )
            assertEquals(3, viewModel.state.value.stations.size)
            viewModel.openCategory(category("11", "US"))
            runCurrent()
            assertEquals(
                "11",
                viewModel.state.value.category
                    ?.id,
            )
            assertEquals(0, viewModel.state.value.stations.size)
            viewModel.openGroup("UK")
            runCurrent()
            assertEquals(
                "20",
                viewModel.state.value.category
                    ?.id,
            )
        }

    /** Rows that left for a moment would lose the remote's focus, which goes back to the channel that was watched. */
    @Test
    fun comingBackFromAChannelKeepsTheListWhileItIsReadAgain() =
        test {
            catalog.categories.value = listOf(category("10", "US"))
            catalog.readingCategory = 1.seconds
            val viewModel = browser()
            val seen = mutableListOf<Int>()
            val browsing = backgroundScope.launch { viewModel.state.collect {} }
            advanceTimeBy(1_001)
            browsing.cancel()
            // Long enough in the player for the list to stop being read.
            advanceTimeBy(60_000)
            backgroundScope.launch { viewModel.state.collect { seen += it.stations.size } }
            advanceTimeBy(500)
            assertEquals(false, viewModel.state.value.loadingStations)
            catalog.setFavorite(testKey(2), true)
            advanceTimeBy(1_000)
            assertEquals(setOf(3), seen.toSet())
            assertEquals(
                listOf(testKey(2)),
                viewModel.state.value.stations
                    .filter { it.favorite }
                    .map { it.station.preferred.key },
            )
        }

    @Test
    fun onlyTheChannelStoppedOnIsLookedUpAndAnotherCategoryStartsAtItsFirst() =
        test {
            catalog.categories.value = listOf(category("10", "US"), category("11", "US"))
            val viewModel = browser()
            watch(viewModel.state)
            val seen = mutableListOf<String?>()
            backgroundScope.launch { viewModel.details.collect { details -> seen += details?.station?.id } }
            runCurrent()
            val stations =
                viewModel.state.value.stations
                    .map { it.station }
            assertEquals(stations[0].id, seen.last())
            viewModel.look(stations[1])
            advanceTimeBy(100)
            viewModel.look(stations[2])
            advanceTimeBy(300)
            assertEquals(listOf(stations[0].id, stations[2].id), seen.filterNotNull())
            // It has no channels, so nothing of the category before stays.
            viewModel.openCategory(category("11", "US"))
            runCurrent()
            assertEquals(null, seen.last())
        }

    @Test
    fun categoriesShowWhileTheirChannelsLoadAndSaySo() =
        test {
            catalog.categories.value = listOf(category("10", "US"), category("11", "US"))
            catalog.readingCategory = 1.seconds
            val viewModel = browser()
            watch(viewModel.state)
            runCurrent()
            // The countries and categories don't wait for the first category's channels.
            assertEquals(true, viewModel.state.value.loaded)
            assertEquals(listOf("US"), viewModel.state.value.groups)
            assertEquals(true, viewModel.state.value.loadingStations)
            advanceTimeBy(1_001)
            assertEquals(false, viewModel.state.value.loadingStations)
            assertEquals(3, viewModel.state.value.stations.size)
            viewModel.openCategory(category("11", "US"))
            runCurrent()
            assertEquals(true, viewModel.state.value.loadingStations)
            assertEquals(0, viewModel.state.value.stations.size)
            advanceTimeBy(1_001)
            assertEquals(false, viewModel.state.value.loadingStations)
        }

    @Test
    fun channelsSwitchBetweenAListAndTilesForTheProfile() =
        test {
            catalog.categories.value = listOf(category("10", "US"))
            val viewModel = browser()
            watch(viewModel.state)
            assertEquals(ChannelView.List, viewModel.state.value.view)
            viewModel.switchView()
            runCurrent()
            assertEquals(ChannelView.Tiles, viewModel.state.value.view)
            // Kept for the profile, so another visit opens as tiles.
            val again = browser()
            watch(again.state)
            assertEquals(ChannelView.Tiles, again.state.value.view)
            assertEquals(3, again.state.value.stations.size)
            again.switchView()
            runCurrent()
            assertEquals(ChannelView.List, viewModel.state.value.view)
        }

    @Test
    fun aHiddenCountryFallsBackToTheFirst() =
        test {
            catalog.categories.value = listOf(category("10", "US"), category("20", "UK"))
            val viewModel = browser()
            watch(viewModel.state)
            viewModel.openGroup("UK")
            runCurrent()
            catalog.categories.value = listOf(category("10", "US"))
            runCurrent()
            assertEquals(
                "US" to "10",
                viewModel.state.value.group to
                    viewModel.state.value.category
                        ?.id,
            )
        }

    @Test
    fun sportsChannelsAreBrowsedSeparately() =
        test {
            catalog.categories.value = listOf(category("10", "US"), category("30", "US", Section.Sports))
            val viewModel = browser(Section.Sports)
            watch(viewModel.state)
            assertEquals(
                listOf("30"),
                viewModel.state.value.categories
                    .map { it.key.id },
            )
        }

    private fun TestScope.search(
        world: FakeWorld = this@PlacesTest.world,
        events: Flow<List<Fixture>> = fixtures,
    ) = SearchViewModel(
        world.observeStations,
        events,
        catalog,
        board,
        world.clock,
        toggle,
        titles,
        titles.findByTopic,
        TitleDownloads(LoadTitles(titles, titles, world.vault, world.clock), backgroundScope),
        setOf(testSource),
        world.guideNow,
        ProgrammeFinder(world.guide, world.observeStations, world.clock),
        world.reminders,
    )

    @Test
    fun aGenreFindsTitlesWhateverTheyAreCalledAndEachOnce() =
        test {
            titles.ofTopic = listOf(testTitle(7), testTitle(8).copy(name = testTitle(7).name))
            val viewModel = search()
            watch(viewModel.state)
            viewModel.search("comedy")
            advanceTimeBy(300)
            assertEquals(listOf(testTitle(7)), viewModel.state.value.byTopic)
            assertEquals(false, viewModel.state.value.foundNothing)
        }

    /** Rows that left for a moment would lose the remote's focus, which goes back to the result that was opened. */
    @Test
    fun comingBackToASearchKeepsWhatItFound() =
        test {
            val slow =
                flow {
                    delay(1.seconds)
                    emitAll(fixtures)
                }
            val viewModel = search(events = slow)
            val searching = backgroundScope.launch { viewModel.state.collect {} }
            viewModel.search("Arsenal")
            advanceTimeBy(2_000)
            val found = viewModel.state.value
            assertEquals(true, found.events.isNotEmpty())
            searching.cancel()
            advanceTimeBy(60_000)
            val seen = mutableListOf<SearchUiState>()
            backgroundScope.launch { viewModel.state.collect { seen += it } }
            advanceTimeBy(2_000)
            assertEquals(setOf(found.events), seen.map { it.events }.toSet())
            assertEquals(false, seen.any { it.searching })
            // Other words are still looked for afresh, and so are the first ones after them.
            listOf("Leeds", "Arsenal").forEach {
                viewModel.search(it)
                runCurrent()
                assertEquals(true, viewModel.state.value.searching)
                advanceTimeBy(300)
                assertEquals(false, viewModel.state.value.searching)
            }
        }

    @Test
    fun searchFindsProgrammesOncePerStationAndRemembersThoseToCome() =
        test {
            val grouped = FakeWorld(testStation("TF1", 1, 2) + testChannel(3))
            val now = grouped.now

            fun on(
                id: Long,
                title: String,
                start: Long,
            ) = ProgrammeMatch(testKey(id), Programme(title, null, now + start, now + start + 60_000))
            grouped.guide.matches.value =
                listOf(
                    on(1, "Le Journal", -1_000),
                    on(2, "Le Journal", -1_000),
                    on(3, "Journal du Soir", 120_000),
                    on(3, "Old Journal", -120_000),
                )
            val viewModel = search(grouped)
            watch(viewModel.state)
            viewModel.search("journal")
            advanceTimeBy(300)
            val found = viewModel.state.value.programmes
            // Both qualities show it, so it's one row; what's over is left out.
            assertEquals(listOf("TF1" to true, "Channel 3" to false), found.map { it.station.name to it.onNow })
            assertEquals(false, viewModel.state.value.foundNothing)
            viewModel.toggleReminder(found[0])
            viewModel.toggleReminder(found[1])
            runCurrent()
            // Only the one to come; what's on now is played instead.
            assertEquals(
                listOf("Journal du Soir"),
                grouped.reminders.all.value
                    .map { it.title },
            )
            assertEquals(
                listOf(false, true),
                viewModel.state.value.programmes
                    .map { it.reminded },
            )
            viewModel.toggleReminder(viewModel.state.value.programmes[1])
            runCurrent()
            assertEquals(emptyList(), grouped.reminders.all.value)
        }

    @Test
    fun searchFindsEventsAndChannelsOnceTypingPauses() =
        test {
            val viewModel = search()
            watch(viewModel.state)
            listOf("C", "Ch", "Channel 3").forEach {
                viewModel.search(it)
                advanceTimeBy(100)
            }
            advanceTimeBy(300)
            assertEquals(listOf("Channel 3"), catalog.searches)
            assertEquals(1, viewModel.state.value.stations.size)
        }

    @Test
    fun newWordsClearWhatWasFoundAndSayASearchIsRunningUntilItEnds() =
        test {
            val viewModel = search()
            watch(viewModel.state)
            viewModel.search("Channel 3")
            advanceTimeBy(300)
            assertEquals(false, viewModel.state.value.searching)
            assertEquals(1, viewModel.state.value.stations.size)
            viewModel.search("Channel 4")
            runCurrent()
            // What the last words found isn't shown for the new ones, nor is "found nothing" before it has looked.
            assertEquals(true, viewModel.state.value.searching)
            assertEquals(emptyList(), viewModel.state.value.stations)
            assertEquals(false, viewModel.state.value.foundNothing)
            advanceTimeBy(300)
            assertEquals(false, viewModel.state.value.searching)
            assertEquals(true, viewModel.state.value.foundNothing)
            viewModel.search("")
            runCurrent()
            assertEquals(false, viewModel.state.value.searching)
        }

    @Test
    fun searchMatchesPartOfTeamNamesAndSkipsFinishedEvents() =
        test {
            val viewModel = search()
            watch(viewModel.state)
            mapOf("man c" to listOf("2"), "arsenal" to listOf("2"), "heat bulls" to listOf("3"), "zzz" to emptyList())
                .forEach { (text, ids) ->
                    viewModel.search(text)
                    advanceTimeBy(300)
                    assertEquals(
                        ids,
                        viewModel.state.value.events
                            .map { it.id },
                        text,
                    )
                }
            assertEquals(true, viewModel.state.value.foundNothing)
            viewModel.search("")
            runCurrent()
            assertEquals(false, viewModel.state.value.foundNothing)
        }

    @Test
    fun loadingEverythingIncludesWhatWasNeverOpenedButNotWhatIsThere() =
        test {
            world.vault.save(testSource, testAccount)
            titles.complete.value = true
            val viewModel = search()
            watch(viewModel.state)
            viewModel.loadEverything()
            runCurrent()
            val loaded = titles.requested.count { it == "everything" }
            assertEquals(2, loaded)
            assertEquals(false, titles.categories.value.isEmpty())
            viewModel.loadEverything()
            runCurrent()
            assertEquals(loaded, titles.requested.count { it == "everything" })
        }

    @Test
    fun searchFindsTitlesAndCanLoadThemAll() =
        test {
            world.vault.save(testSource, testAccount)
            titles.titles.value = mapOf("A" to listOf(testTitle(7)))
            val viewModel = search()
            watch(viewModel.state)
            viewModel.search("Title 7")
            advanceTimeBy(300)
            assertEquals(listOf(testTitle(7)), viewModel.state.value.titles)
            assertEquals(false, viewModel.state.value.searchesEverything)
            viewModel.loadEverything()
            viewModel.loadEverything()
            runCurrent()
            assertEquals(2, titles.requested.count { it == "everything" })
            assertEquals(true to Operation.Done, viewModel.state.value.let { it.searchesEverything to it.loading })
        }
}
