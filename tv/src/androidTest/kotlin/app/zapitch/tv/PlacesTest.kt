package app.zapitch.tv

import android.text.format.DateFormat
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.tv.material3.Text
import app.zapitch.domain.model.AppRelease
import app.zapitch.domain.model.Category
import app.zapitch.domain.model.CategoryGroup
import app.zapitch.domain.model.CategoryKey
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.DeviceId
import app.zapitch.domain.model.DeviceKey
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.PairedDevice
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.ReleaseFile
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.Source
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.Suggestion
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategory
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.model.VersionName
import app.zapitch.presentation.browse.ChannelBrowserUiState
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.groups.GroupSection
import app.zapitch.presentation.guide.GuideCursor
import app.zapitch.presentation.guide.GuideDay
import app.zapitch.presentation.guide.GuideRow
import app.zapitch.presentation.guide.GuideTab
import app.zapitch.presentation.guide.GuideUiState
import app.zapitch.presentation.home.HomeUiState
import app.zapitch.presentation.library.LibraryShelf
import app.zapitch.presentation.library.LibraryUiState
import app.zapitch.presentation.ondemand.TitleBrowserUiState
import app.zapitch.presentation.profile.RemovedChoice
import app.zapitch.presentation.search.FoundProgramme
import app.zapitch.presentation.search.SearchUiState
import app.zapitch.presentation.source.SourcesUiState
import app.zapitch.presentation.sports.FixtureFilter
import app.zapitch.presentation.sports.FixtureRow
import app.zapitch.presentation.sports.SportsUiState
import app.zapitch.presentation.sync.PairState
import app.zapitch.presentation.update.UpdateState
import app.zapitch.presentation.update.UpdateStep
import app.zapitch.tv.platform.AppVersion
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.groups.GroupsPane
import app.zapitch.tv.ui.guide.GuideMoves
import app.zapitch.tv.ui.guide.GuidePlace
import app.zapitch.tv.ui.home.HomePlace
import app.zapitch.tv.ui.library.HistoryActions
import app.zapitch.tv.ui.library.LibraryPlace
import app.zapitch.tv.ui.library.MyListActions
import app.zapitch.tv.ui.live.ChannelBrowser
import app.zapitch.tv.ui.live.LiveCorner
import app.zapitch.tv.ui.ondemand.TitleBrowser
import app.zapitch.tv.ui.profile.ProfilesPane
import app.zapitch.tv.ui.reminder.ReminderBanner
import app.zapitch.tv.ui.search.SearchPlace
import app.zapitch.tv.ui.settings.AboutPane
import app.zapitch.tv.ui.settings.PlaybackPane
import app.zapitch.tv.ui.settings.SettingsPlace
import app.zapitch.tv.ui.settings.SettingsTopic
import app.zapitch.tv.ui.shell.Place
import app.zapitch.tv.ui.shell.ShellScreen
import app.zapitch.tv.ui.source.SourcesPane
import app.zapitch.tv.ui.sports.FollowsPane
import app.zapitch.tv.ui.sports.SportsPlace
import app.zapitch.tv.ui.sports.SportsTab
import app.zapitch.tv.ui.sync.DevicesPane
import app.zapitch.tv.ui.theme.ZapitchTheme
import app.zapitch.tv.ui.update.UpdateCard
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Date
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Every place is fully usable with a remote. */
@RunWith(AndroidJUnit4::class)
class PlacesTest : RemoteTest() {
    private val events = mutableListOf<String>()
    private val profile = Profile(ProfileId(1), "Me", ProfileColor.Lime, emptySet())
    private val fixtures =
        (1..9).map {
            Fixture(
                "$it",
                "Home $it – Away $it",
                listOf("Home $it", "Away $it"),
                Sport.Soccer,
                null,
                listOf(channel(1)),
            )
        }

    private fun titles(count: Int) =
        (1L..count).map { Title(TitleKey(SourceId(1), TitleKind.Movie, it), "Title $it", year = 2020) }

    private fun showIn(
        place: Place,
        content: @Composable () -> Unit,
    ) = show { ShellScreen(place, profile, inFront = true, {}, {}) { content() } }

    @Test
    fun homeRowsAreReachableAndRememberTheirCard() {
        showIn(Place.Home) {
            HomePlace(
                HomeUiState(loaded = true, fixtures.take(3), emptyList(), stations(4), stations(6)),
                onFixture = { events += it.title },
                onContinue = {},
                onPlay = { _, station -> events += station.name },
                onReminder = {},
                onToggleFavorite = {},
                onTitle = {},
                onBrowse = {},
                onFollow = {},
            )
        }
        assertFocused("Home 1 – Away 1")
        press(listOf(right, ok, down, ok))
        press(listOf(up))
        assertFocused("Home 2 – Away 2")
        assertEquals("Home 2 – Away 2", events.first())
        assertEquals(2, events.size)
    }

    @Test
    fun homeShowsPlaceholdersWhileAnEmptyOnesChannelsDownloadThenItsRows() {
        var state by mutableStateOf(HomeUiState(loaded = true, refresh = Operation.Running))
        showIn(Place.Home) {
            HomePlace(
                state,
                onFixture = {},
                onContinue = {},
                onPlay = { _, station -> events += station.name },
                onReminder = {},
                onToggleFavorite = {},
                onTitle = {},
                onBrowse = {},
                onFollow = {},
            )
        }
        awaitDescribed("Loading channels…")
        // Not the welcome to someone new, whose buttons would vanish under the focus.
        compose.onNodeWithText("Browse Live TV").assertDoesNotExist()
        state = HomeUiState(loaded = true, recent = stations(4), refresh = Operation.Done)
        compose.onNodeWithContentDescription("Loading channels…").assertDoesNotExist()
        // By itself: nothing could have focus until now.
        assertFocused("Channel 1")
        press(listOf(ok))
        assertEquals(listOf("Channel 1"), events)
    }

    @Test
    fun homeShowsMyListAndHowLongIsLeft() {
        val film = Title(TitleKey(SourceId(1), TitleKind.Movie, 1), "Kept film", year = 2012)
        val unfinished =
            ContinueItem(
                PlayableKey(TitleKey(SourceId(1), TitleKind.Movie, 2)),
                "Half watched",
                posterUrl = null,
                progress = Progress(positionMillis = 600_000, durationMillis = 1_800_000),
            )
        showIn(Place.Home) {
            HomePlace(
                HomeUiState(loaded = true, unfinished = listOf(unfinished), myList = listOf(film)),
                onFixture = {},
                onContinue = {},
                onPlay = { _, _ -> },
                onReminder = {},
                onToggleFavorite = {},
                onTitle = { events += it.name },
                onBrowse = {},
                onFollow = {},
            )
        }
        assertFocused("Half watched")
        compose.onNodeWithText("20 min left").assertExists()
        press(listOf(down, ok))
        assertEquals(listOf("Kept film"), events)
    }

    @Test
    fun homeSaysWhichTitleIsInFocusAndBringsItsRowToTheTop() {
        val films = titles(2)
        val half =
            ContinueItem(
                PlayableKey(films[0].key),
                "Half watched",
                posterUrl = null,
                progress = Progress(600_000, 1_800_000),
                backdropUrl = "wide",
            )
        val looks = mutableListOf<Pair<Long?, String?>>()
        showIn(Place.Home) {
            HomePlace(
                HomeUiState(loaded = true, unfinished = listOf(half), recent = stations(3), newest = films),
                onFixture = {},
                onContinue = {},
                onPlay = { _, _ -> },
                onReminder = {},
                onToggleFavorite = {},
                onTitle = {},
                onBrowse = {},
                onFollow = {},
                onLook = { key, picture -> looks += key?.id to picture },
            )
        }
        assertFocused("Half watched")
        press(listOf(down))
        assertFocused("Title 1")
        press(listOf(down))
        assertFocused("Channel 1")
        assertEquals(listOf(1L to "wide", 1L to null, null to null), looks)
        compose.onNodeWithText("Channel 1").assertIsDisplayed()
        compose.onNodeWithText("Continue watching").assertIsNotDisplayed()
        press(listOf(up, up))
        assertFocused("Half watched")
        compose.onNodeWithText("Continue watching").assertIsDisplayed()
    }

    @Test
    fun homeHasWhatWasAddedLatelyBeforeChannels() {
        val kept = Title(TitleKey(SourceId(1), TitleKind.Movie, 1), "Kept film", year = 2012)
        val added = Title(TitleKey(SourceId(1), TitleKind.Show, 2), "New show")
        showIn(Place.Home) {
            HomePlace(
                HomeUiState(loaded = true, recent = stations(2), myList = listOf(kept), newest = listOf(added, kept)),
                onFixture = {},
                onContinue = {},
                onPlay = { _, _ -> },
                onReminder = {},
                onToggleFavorite = {},
                onTitle = { events += it.name },
                onBrowse = {},
                onFollow = {},
            )
        }
        assertFocused("Kept film")
        press(listOf(down, down))
        assertFocused("Channel 1")
        press(listOf(up))
        compose.onNodeWithText("Recently added").assertExists()
        assertFocused("New show")
        // The same film in two rows: each row keeps its own.
        press(listOf(right))
        assertFocused("Kept film")
        press(listOf(ok))
        assertEquals(listOf("Kept film"), events)
        press(listOf(up))
        assertFocused("Kept film")
    }

    @Test
    fun homeSuggestsUnderWhatWasAddedAndStaysStillWhenItDoes() {
        val films = titles(3)
        val before = HomeUiState(loaded = true, newest = films, recent = stations(3))
        var state by mutableStateOf(before)
        showIn(Place.Home) {
            HomePlace(
                state,
                onFixture = {},
                onContinue = {},
                onPlay = { _, _ -> },
                onReminder = {},
                onToggleFavorite = {},
                onTitle = { events += it.name },
                onBrowse = {},
                onFollow = {},
            )
        }
        press(listOf(down))
        assertFocused("Channel 1")
        val like = (11L..13).map { Title(TitleKey(SourceId(1), TitleKind.Movie, it), "Like $it") }
        state = before.copy(suggestions = listOf(Suggestion(films[0].key, "Night Train", like)))
        compose.waitForIdle()
        assertFocused("Channel 1")
        press(listOf(up))
        compose.onNodeWithText("Because you watched Night Train").assertIsDisplayed()
        assertFocused("Like 11")
        press(listOf(right, ok))
        assertEquals(listOf("Like 12"), events)
        press(listOf(up))
        assertFocused("Title 1")
    }

    @Test
    fun homeStaysStillWhileChannelsDownloadAndWhatIsOnTurnsUp() {
        val films = titles(3)
        val running =
            HomeUiState(loaded = true, myList = films, recent = stations(3), refresh = Operation.Running)
        var state by mutableStateOf(running)
        showIn(Place.Home) {
            HomePlace(
                state,
                onFixture = {},
                onContinue = {},
                onPlay = { _, _ -> },
                onReminder = {},
                onToggleFavorite = {},
                onTitle = {},
                onBrowse = {},
                onFollow = {},
            )
        }
        assertFocused("Title 1")
        compose.onNodeWithText("Loading channels…").assertDoesNotExist()

        fun top(text: String) =
            compose
                .onNodeWithText(text)
                .fetchSemanticsNode()
                .boundsInRoot.top
        val before = top("My list")
        state = running.copy(events = fixtures.take(2), refresh = Operation.Done)
        compose.waitForIdle()
        assertEquals(before, top("My list"))
        state = state.copy(refresh = Operation.Failed(UiError.Unreachable))
        compose.waitForIdle()
        assertEquals(before, top("My list"))
        // Nor when a row turns up above the one in focus.
        press(listOf(down, down))
        assertFocused("Channel 1")
        val row = top("Watched recently")
        state = state.copy(newest = films)
        compose.waitForIdle()
        assertFocused("Channel 1")
        assertEquals(row, top("Watched recently"))
    }

    @Test
    fun anEmptyHomePointsSomewhere() {
        showIn(Place.Home) {
            HomePlace(
                HomeUiState(loaded = true),
                {},
                {},
                { _, _ -> },
                {},
                {},
                {},
                { events += "browse" },
                { events += "follow" },
            )
        }
        assertFocused("Browse Live TV")
        press(listOf(ok, right, ok))
        assertEquals(listOf("browse", "follow"), events)
    }

    @Test
    fun liveTvGoesFromCountryToCategoryToChannel() {
        val categories = listOf("News", "Kids").map { Category(CategoryKey(SourceId(1), it), it, "US") }
        showIn(Place.LiveTv) {
            ChannelBrowser(
                ChannelBrowserUiState(true, listOf("US", "UK"), "US", categories, categories.first().key, stations(30)),
                lastPlayed = null,
                onGroup = { events += it },
                onCategory = { events += it.name },
                onPlay = { _, station -> events += station.name },
                onToggleFavorite = {},
            )
        }
        assertFocused("US")
        press(listOf(right, ok, down))
        assertFocused("News")
        press(listOf(down, ok, right, ok))
        assertEquals(listOf("UK", "Kids"), events.take(2))
        assertEquals(true, events.last().startsWith("Channel"))
        press(listOf(left))
        assertFocused("Kids")
    }

    /** Shows a channel playing beside Live TV's lists, and returns whether it still is. */
    private fun showCorner(idle: Duration): () -> Boolean {
        val categories = listOf(Category(CategoryKey(SourceId(1), "News"), "News", "US"))
        val all = stations(3)
        var playing by mutableStateOf(true)
        showIn(Place.LiveTv) {
            ChannelBrowser(
                ChannelBrowserUiState(true, listOf("US"), "US", categories, categories.first().key, all),
                lastPlayed = null,
                onGroup = {},
                onCategory = {},
                onPlay = { _, _ -> },
                onToggleFavorite = {},
                corner =
                    LiveCorner(all.first().station, { events += "full screen" }, { playing = false }, idle) {}
                        .takeIf { playing },
                onLook = { events += it.name },
            )
        }
        press(listOf(down, right, down))
        assertFocused("Channel 2")
        return { playing }
    }

    @Test
    fun aChannelBesideTheListsOpensFullScreenAndStopReturnsToTheChannelInFocus() {
        val playing = showCorner(10.minutes)
        assertEquals(listOf("Channel 1", "Channel 2"), events)
        press(listOf(right, ok))
        assertEquals("full screen", events.last())
        press(listOf(down))
        assertFocused("Stop")
        press(listOf(ok))
        assertEquals(false, playing())
        assertFocused("Channel 2")
    }

    @Test
    fun aChannelBesideTheListsStopsOnceNothingIsPressed() {
        val playing = showCorner(3.seconds)
        press(listOf(right))
        compose.waitUntil(10_000) { !playing() }
        assertFocused("Channel 2")
    }

    @Test
    fun liveTvShowsPlaceholdersForChannelsStillLoadingAndKeepsFocusOnTheCategory() {
        val categories = listOf("News", "Kids").map { Category(CategoryKey(SourceId(1), it), it, "US") }
        val ready = ChannelBrowserUiState(true, listOf("US"), "US", categories, categories.first().key, stations(3))
        var state by mutableStateOf(ready)
        showIn(Place.LiveTv) {
            ChannelBrowser(
                state,
                lastPlayed = null,
                onGroup = {},
                onCategory = {
                    events += it.name
                    state = ready.copy(category = it.key, stations = emptyList(), loadingStations = true)
                },
                onPlay = { _, station -> events += station.name },
                onToggleFavorite = {},
            )
        }
        press(listOf(down, down, ok))
        assertEquals(listOf("Kids"), events)
        // Placeholders appear only once loading takes a moment, and never take focus from the category.
        awaitDescribed("Loading channels…")
        assertFocused("Kids")
        state = ready.copy(category = categories.last().key)
        compose.onNodeWithContentDescription("Loading channels…").assertDoesNotExist()
        press(listOf(right, ok))
        assertEquals(true, events.last().startsWith("Channel"))
    }

    @Test
    fun liveTvSwitchesToTilesAndKeepsTheWayAround() {
        val categories = listOf("News", "Kids").map { Category(CategoryKey(SourceId(1), it), it, "US") }
        var view by mutableStateOf(ChannelView.List)
        showIn(Place.LiveTv) {
            ChannelBrowser(
                ChannelBrowserUiState(
                    true,
                    listOf("US", "UK"),
                    "US",
                    categories,
                    categories.first().key,
                    stations(30),
                    view,
                ),
                lastPlayed = null,
                onGroup = { events += it },
                onCategory = { events += it.name },
                onPlay = { _, station -> events += station.name },
                onToggleFavorite = {},
                onSwitchView = {
                    events += "switch"
                    view = if (view == ChannelView.List) ChannelView.Tiles else ChannelView.List
                },
            )
        }
        assertFocused("US")
        press(listOf(right, right))
        assertFocused("Show as tiles")
        press(listOf(ok))
        // The button stays focused, and now offers the way back.
        assertFocused("Show as a list")
        press(listOf(down))
        // A card, which holds its texts itself: the one under the button.
        assertFocused("Channel 3")
        press(listOf(up))
        assertFocused("Show as a list")
        // The way a viewer comes: a country, a category, then its channels, and back.
        press(listOf(left))
        assertFocused("UK")
        press(listOf(down))
        assertFocused("News")
        // Back into the cards, focus returns to the one it left.
        press(listOf(right))
        assertFocused("Channel 3")
        press(listOf(ok))
        assertEquals(listOf("switch", "Channel 3"), events)
        press(listOf(left, left))
        assertFocused("Channel 1")
        press(listOf(left))
        assertFocused("News")
        press(listOf(up))
        assertFocused("UK")
    }

    @Test
    fun sportsShowsEventsFirstAndChannelsInTheirOwnTab() {
        var tab by mutableStateOf(SportsTab.LiveNow)
        val state =
            SportsUiState(
                loaded = true,
                filters = listOf(FixtureFilter.All, FixtureFilter.OfSport(Sport.Soccer)),
                rows = fixtures.map { FixtureRow(it, followed = false, live = true) },
            )
        showIn(Place.Sports) {
            SportsPlace(
                state,
                tab,
                onTab = { tab = it },
                onFilter = { events += "filter" },
                onOpen = { events += it.title },
                channels = { LibraryPlace(LibraryUiState(), null, {}, {}, {}, {}, HistoryActions({}, {}, {})) },
            )
        }
        assertFocused("Live now (0)")
        press(listOf(down, right, ok, down, ok))
        assertEquals(listOf("filter", "Home 1 – Away 1"), events)
        press(listOf(up, up))
        press(listOf(right, right, right, ok))
        assertEquals(SportsTab.Channels, tab)
    }

    @Test
    fun searchResultsAreReachable() {
        showIn(Place.Search) {
            SearchPlace(
                SearchUiState(
                    "",
                    fixtures.take(1),
                    titles(1),
                    stations = stations(2),
                    missing = setOf(TitleKind.Movie),
                ),
                {},
                onFixture = { events += it.title },
                onTitle = { events += it.name },
                onLoadEverything = { events += "everything" },
                onPlay = { events += it.name },
                onToggleFavorite = {},
            )
        }
        assertFocused("Team, event, programme, movie, show or channel")
        press(List(5) { listOf(down, ok) }.flatten())
        assertEquals(listOf("Home 1 – Away 1", "Title 1", "Channel 1", "Channel 2", "everything"), events)
    }

    @Test
    fun titlesOfAGenreAreARowOnTheWayToThoseByName() {
        val (named, first, second) = titles(3)
        showIn(Place.Search) {
            SearchPlace(
                SearchUiState("comedy", titles = listOf(named), byTopic = listOf(first, second)),
                {},
                onFixture = {},
                onTitle = { events += it.name },
                onLoadEverything = {},
                onPlay = {},
                onToggleFavorite = {},
            )
        }
        compose.onNodeWithText("By genre and category").assertExists()
        press(listOf(down, ok, right, ok, down, ok))
        assertEquals(listOf("Title 2", "Title 3", "Title 1"), events)
    }

    @Test
    fun comingBackFromATitleOfAGenreLandsOnItsPoster() {
        var away by mutableStateOf(false)
        show {
            val states = rememberSaveableStateHolder()
            if (away) {
                TvRow("Away", {})
            } else {
                states.SaveableStateProvider("search") {
                    ShellScreen(Place.Search, profile, inFront = true, {}, {}) {
                        SearchPlace(
                            SearchUiState("comedy", byTopic = titles(5)),
                            {},
                            onFixture = {},
                            onTitle = { away = true },
                            onLoadEverything = {},
                            onPlay = {},
                            onToggleFavorite = {},
                        )
                    }
                }
            }
        }
        press(listOf(down, right, right))
        assertFocused("Title 3")
        press(listOf(ok))
        compose.waitUntil { away }
        compose.onNodeWithText("Away").assertExists()
        away = false
        assertFocused("Title 3")
    }

    @Test
    fun aSearchRunningShowsPlaceholdersThatFocusPassesOverThenWhatItFound() {
        var state by mutableStateOf(SearchUiState("channel", searching = true))
        showIn(Place.Search) {
            SearchPlace(
                state,
                {},
                onFixture = {},
                onTitle = {},
                onLoadEverything = {},
                onPlay = { events += it.name },
                onToggleFavorite = {},
            )
        }
        awaitDescribed("Searching")
        compose.onNodeWithText("Nothing found", substring = true).assertDoesNotExist()
        press(listOf(down))
        // The field keeps focus: placeholders can't take it.
        assertFocused("channel")
        state = SearchUiState("channel", stations = stations(1))
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Searching").assertDoesNotExist()
        press(listOf(down, ok))
        assertEquals(listOf("Channel 1"), events)
    }

    @Test
    fun programmesFoundSayWhenAndWhereAndAreReachable() {
        val now = System.currentTimeMillis()
        val station = stations(1).single().station
        val later = Programme("Evening Report", null, now + 3_600_000, now + 7_200_000)
        val programmes =
            listOf(
                FoundProgramme(station, Programme("Morning Brief", null, now - 60_000, now + 60_000), onNow = true),
                FoundProgramme(station, later, onNow = false, reminded = true),
            )
        showIn(Place.Search) {
            SearchPlace(
                SearchUiState("report", programmes = programmes),
                {},
                onFixture = {},
                onTitle = {},
                onLoadEverything = {},
                onPlay = {},
                onToggleFavorite = {},
                onProgramme = { events += it.programme.title },
            )
        }
        compose.onNodeWithText("On TV").assertExists()
        compose.onNodeWithText("On now  ·  Channel 1").assertExists()
        val time = DateFormat.getTimeFormat(compose.activity).format(Date(later.startMillis))
        compose.onNodeWithText(time, substring = true).assertExists()
        press(listOf(down, ok, down, ok))
        assertEquals(listOf("Morning Brief", "Evening Report"), events)
    }

    @Test
    fun libraryHasShelvesAndChannels() {
        showIn(Place.Library) {
            LibraryPlace(
                LibraryUiState(true, LibraryShelf.Favorites, stations(3)),
                lastPlayed = null,
                onShelf = { events += it.name },
                onPlay = { events += it.name },
                onToggleFavorite = {},
                onTitle = {},
                history = HistoryActions({}, {}, {}),
            )
        }
        assertFocused("Favorites")
        press(listOf(right, ok, down, ok))
        assertEquals(listOf("MyList", "Channel 1"), events)
    }

    @Test
    fun settingsTopicsOpenBesideTheList() {
        var topic by mutableStateOf(SettingsTopic.Profiles)
        showIn(Place.Settings) {
            SettingsPlace(topic, { topic = it }) { shown ->
                when (shown) {
                    SettingsTopic.Profiles -> {
                        ProfilesPane(listOf(profile), { events += "edit" }, { events += "add" })
                    }

                    SettingsTopic.Sources -> {
                        Sources()
                    }

                    SettingsTopic.Countries -> {
                        Countries()
                    }

                    SettingsTopic.Follows -> {
                        FollowsPane(Follows(), {}, {}, { events += it.name })
                    }

                    SettingsTopic.Playback -> {
                        PlaybackPane(
                            PlaybackSettings(),
                            { events += "start" },
                            {},
                            {},
                            {},
                            {},
                            {},
                            {},
                            {},
                            {},
                            true,
                            {},
                            true,
                        )
                    }

                    SettingsTopic.Devices -> {
                        DevicesPane(PairState.Off, emptyList(), { events += "pair" }, {}, {}, {}, {}, {})
                    }

                    SettingsTopic.About -> {
                        AboutPane(
                            AppVersion("1", 1),
                            UpdateState(),
                            onToggleAutomatic = { events += "automatic" },
                            onCheck = { events += "check" },
                            onUpdate = { events += "update" },
                        )
                    }
                }
            }
        }
        assertFocused("Profiles")
        listOf("edit", "add-source", "US", "Soccer", "start", "pair", "check").forEachIndexed { index, expected ->
            press(List(index) { down } + ok)
            press(listOf(right))
            press(listOf(ok))
            assertEquals(expected, events.last())
            press(listOf(left))
            assertFocused(compose.activity.getString(SettingsTopic.entries[index].label))
            press(List(index) { up })
        }
    }

    @Test
    fun everyPlaybackSettingIsReachedOnAScreenTooShortForThemAll() {
        val nothing = {}
        showIn(Place.Settings) {
            SettingsPlace(SettingsTopic.Playback, {}) {
                PlaybackPane(
                    PlaybackSettings(),
                    nothing,
                    nothing,
                    nothing,
                    nothing,
                    nothing,
                    nothing,
                    nothing,
                    nothing,
                    nothing,
                    canMatchFrameRate = true,
                    onHomeScreenRow = { events += "row" },
                    hasHomeScreenRow = true,
                )
            }
        }
        press(listOf(right) + List(9) { down })
        assertFocused("Continue watching on the TV's home screen")
        compose.onNodeWithText("Continue watching on the TV's home screen").assertIsDisplayed()
        press(listOf(ok))
        assertEquals(listOf("row"), events)
        press(listOf(left))
        assertFocused("Playback")
    }

    @Test
    fun aPressMeantToStopNeverSharesALogin() {
        var state by mutableStateOf<PairState>(PairState.Waiting("10.0.0.2:4000"))
        showIn(Place.Settings) {
            DevicesPane(
                state,
                emptyList(),
                { events += "start" },
                { events += "agree" },
                { events += "stop" },
                {},
                {},
                {},
            )
        }
        press(listOf(right))
        state = PairState.Matching("123456")
        compose.waitForIdle()
        press(listOf(ok))
        assertEquals(listOf("stop"), events)
        press(listOf(up, ok))
        assertEquals(listOf("stop", "agree"), events)
        state = PairState.Finishing
        compose.waitForIdle()
        press(listOf(ok))
        assertEquals("stop", events.last())
        for (over in listOf(PairState.Paired("Office"), PairState.Failed)) {
            events.clear()
            state = over
            compose.waitForIdle()
            press(listOf(ok))
            assertEquals(listOf("start"), events)
        }
    }

    @Test
    fun aDeviceIsForgottenOnASecondPressAfterAllTheRest() {
        val mac = PairedDevice(DeviceId("mac"), "Office", DeviceKey("key"))
        var devices by mutableStateOf(listOf(mac))
        showIn(Place.Settings) {
            DevicesPane(PairState.Off, devices, {}, {}, {}, { devices = emptyList() }, {}, {})
        }
        press(listOf(right, down, down, down))
        assertFocused("Stop syncing")
        press(listOf(ok))
        assertFocused("Press again")
        press(listOf(up, down, ok))
        assertEquals("leaving it calls it off", listOf(mac), devices)
        press(listOf(ok))
        compose.waitForIdle()
        assertEquals(emptyList<PairedDevice>(), devices)
        compose.onNode(isFocused()).assertExists("focus went with the device")
    }

    @Test
    fun removingSaysWhenItReachesOtherDevices() {
        var synced by mutableStateOf(false)
        val state = SourcesUiState(listOf(Source(SourceId(1), "A", 0)), removeRequested = SourceId(1))
        showIn(Place.Settings) { SourcesPane(state, synced, {}, {}, {}, {}) }
        press(listOf(right, down, right, right))
        assertFocused("Press again to erase its login and favorites")
        synced = true
        assertFocused("Press again to erase it on all your devices")
    }

    @Composable
    private fun Sources() =
        SourcesPane(
            SourcesUiState(listOf(Source(SourceId(1), "A", 0), Source(SourceId(2), "B", 0))),
            synced = false,
            onAdd = { events += "add-source" },
            onEdit = { events += "edit ${it.value}" },
            onRefresh = { events += "refresh ${it.value}" },
            onRemove = { events += "remove ${it.value}" },
        )

    @Composable
    private fun Countries() {
        val groups = listOf("US", "UK").map { CategoryGroup(SourceId(1), it, 3, selected = false) }
        GroupsPane(listOf(GroupSection("S", groups)), { events += it.name }, { events += "US" })
    }

    @Test
    fun everySourceActionIsReachableAndRemoveIsNeverFirst() {
        showIn(Place.Settings) { Sources() }
        assertFocused("Add source")
        press(listOf(ok, down))
        assertFocused("Edit")
        press(listOf(ok, right, ok, right, ok))
        assertEquals(listOf("add-source", "edit 1", "refresh 1", "remove 1"), events)
        press(listOf(down))
        assertFocused("Edit")
        press(listOf(ok, right, ok, right, ok))
        assertEquals(listOf("edit 2", "refresh 2", "remove 2"), events.takeLast(3))
    }

    @Test
    fun followedTeamsCanBeRemoved() {
        showIn(Place.Settings) {
            FollowsPane(Follows(teams = setOf("Arsenal")), {}, { events += it }, {})
        }
        assertFocused("Soccer")
        press(listOf(right) + List(2) { down } + ok)
        assertEquals(listOf("Arsenal"), events)
    }

    @Test
    fun moviesGoFromLanguageToCategoryToPoster() {
        val categories =
            listOf(
                "Drama",
                "Comedy",
            ).map { TitleCategory(TitleCategoryKey(SourceId(1), TitleKind.Movie, it), it, "EN") }
        showIn(Place.Movies) {
            TitleBrowser(
                "Movies",
                TitleBrowserUiState(
                    listOf("EN", "FR"),
                    "EN",
                    categories,
                    categories.first().key,
                    titles(40),
                    Operation.Done,
                ),
                onGroup = { events += it },
                onCategory = { events += it.name },
                onOpen = { events += it.name },
                onSearch = { events += "search ${it?.name}" },
            )
        }
        assertFocused("Drama")
        press(listOf(up, right, right, left, ok, right))
        assertFocused("Search")
        press(listOf(ok, down))
        press(List(5) { left } + listOf(down, ok, right, ok))
        assertEquals(listOf("FR", "search Drama", "Comedy"), events.take(3))
        assertEquals(true, events.last().startsWith("Title"))
        press(listOf(down, down, down))
        press(listOf(ok))
        assertEquals(true, events.last().startsWith("Title"))
        press(listOf(left))
        assertFocused("Comedy")
    }

    @Test
    fun moviesShowPlaceholdersWhileLoadingAndKeepFocusOnTheCategory() {
        val categories =
            listOf(
                "Drama",
                "Comedy",
            ).map { TitleCategory(TitleCategoryKey(SourceId(1), TitleKind.Movie, it), it, "EN") }
        val ready =
            TitleBrowserUiState(listOf("EN"), "EN", categories, categories.first().key, titles(10), Operation.Done)
        var state by mutableStateOf(TitleBrowserUiState())
        showIn(Place.Movies) {
            TitleBrowser(
                "Movies",
                state,
                onGroup = {},
                onCategory = {
                    events += it.name
                    state = ready.copy(category = it.key, titles = emptyList(), loading = Operation.Running)
                },
                onOpen = { events += it.name },
                onSearch = {},
            )
        }
        // Categories and posters both wait at first, with nothing for focus to land on.
        awaitDescribed("Loading…")
        assertEquals(2, compose.onAllNodes(hasContentDescription("Loading…")).fetchSemanticsNodes().size)
        compose.onNodeWithText("Loading…").assertDoesNotExist()
        state = ready
        compose.onNodeWithContentDescription("Loading…").assertDoesNotExist()
        assertFocused("Drama")
        press(listOf(down, ok))
        assertEquals(listOf("Comedy"), events)
        awaitDescribed("Loading…")
        assertFocused("Comedy")
        state = ready.copy(category = categories.last().key)
        compose.onNodeWithContentDescription("Loading…").assertDoesNotExist()
        press(listOf(right, ok))
        assertEquals(true, events.last().startsWith("Title"))
    }

    @Test
    fun continueWatchingComesBeforeChannels() {
        val item =
            ContinueItem(
                PlayableKey(titles(1).single().key),
                "Title 1",
                null,
                progress = Progress(50_000, 100_000),
            )
        showIn(Place.Home) {
            HomePlace(
                HomeUiState(loaded = true, unfinished = listOf(item), recent = stations(2)),
                onFixture = {},
                onContinue = { events += it.name },
                onPlay = { _, station -> events += station.name },
                onReminder = {},
                onToggleFavorite = {},
                onTitle = {},
                onBrowse = {},
                onFollow = {},
            )
        }
        press(listOf(ok, down, ok))
        assertEquals(listOf("Title 1", "Channel 1"), events)
    }

    @Test
    fun favoritesArePutInOrderWithOkAndUpAndDown() {
        var favorites by mutableStateOf(
            LibraryUiState(
                true,
                LibraryShelf.Favorites,
                stations(3).mapIndexed { index, item -> item.copy(favorite = true, number = index + 1) },
            ),
        )
        showIn(Place.Library) {
            LibraryPlace(
                favorites,
                lastPlayed = null,
                onShelf = {},
                onPlay = { events += "play ${it.name}" },
                onToggleFavorite = {},
                onTitle = {},
                history = HistoryActions({}, {}, {}),
                onMoveFavorite = { station, up ->
                    events += "move ${station.name} ${if (up) "up" else "down"}"
                    val order = favorites.stations.toMutableList()
                    val from = order.indexOfFirst { it.station == station }
                    order.add(if (up) from - 1 else from + 1, order.removeAt(from))
                    favorites =
                        favorites.copy(stations = order.mapIndexed { index, item -> item.copy(number = index + 1) })
                },
            )
        }
        assertFocused("Favorites")
        press(listOf(right, right, right))
        assertFocused("Put in order")
        press(listOf(ok))
        assertFocused("Done")
        press(listOf(down, down, ok, up))
        assertEquals(listOf("move Channel 2 up"), events)
        // Focus moves with it, and it can go on moving.
        assertFocused("Channel 2")
        press(listOf(down))
        assertEquals("move Channel 2 down", events.last())
        // OK puts it down, so down moves focus again; Back leaves, and OK plays again.
        press(listOf(ok, down))
        assertFocused("Channel 3")
        pressBack()
        press(listOf(ok))
        assertEquals("play Channel 3", events.last())
    }

    @Test
    fun myListShowsOneKindAndChangesOrderWithOneButton() {
        val movie = titles(1).single().let { it.copy(key = it.key.copy(kind = TitleKind.Movie), name = "A movie") }
        val show = titles(2).last().let { it.copy(key = it.key.copy(kind = TitleKind.Show), name = "A show") }
        val all = listOf(movie, show)
        var list by mutableStateOf(LibraryUiState(true, LibraryShelf.MyList, titles = all))
        showIn(Place.Library) {
            LibraryPlace(
                list,
                lastPlayed = null,
                onShelf = {},
                onPlay = {},
                onToggleFavorite = {},
                onTitle = { events += "title ${it.id}" },
                history = HistoryActions({}, {}, {}),
                myList =
                    MyListActions(
                        onKind = { kind ->
                            events += "only $kind"
                            list = list.copy(kind = kind, titles = all.filter { kind == null || it.key.kind == kind })
                        },
                        onNextOrder = {
                            events += "next"
                            list = list.copy(order = MyListOrder.Name)
                        },
                    ),
            )
        }
        assertFocused("Favorites")
        press(listOf(right, right, right))
        assertFocused("Recently added first")
        press(listOf(ok))
        // The button stays focused and says the new order.
        assertFocused("A to Z")
        // Down from My list lands on the filter just below it.
        press(listOf(left, left, down))
        assertFocused("Movies")
        press(listOf(right, ok))
        assertEquals(listOf("next", "only Show"), events)
        compose.onNodeWithText("A movie").assertDoesNotExist()
        press(listOf(down, ok))
        assertEquals("title ${show.key.id}", events.last())
    }

    @Test
    fun aKindMissingFromMyListSaysSoAndKeepsTheFilter() {
        showIn(Place.Library) {
            LibraryPlace(
                LibraryUiState(true, LibraryShelf.MyList, kind = TitleKind.Movie),
                lastPlayed = null,
                onShelf = {},
                onPlay = {},
                onToggleFavorite = {},
                onTitle = {},
                history = HistoryActions({}, {}, {}),
            )
        }
        compose.onNodeWithText("No movies in your list.").assertExists()
        press(listOf(down))
        assertFocused("All")
        // The sort button stays, so the shelves keep their place.
        press(listOf(up, right, right, right))
        assertFocused("Recently added first")
    }

    private var history by mutableStateOf(LibraryUiState())

    private fun showHistory() {
        val watched =
            titles(2).map { ContinueItem(PlayableKey(it.key), it.name, null, progress = Progress(50_000, 100_000)) }
        history = LibraryUiState(true, LibraryShelf.History, stations(2), watched = watched)
        showIn(Place.Library) {
            LibraryPlace(
                history,
                lastPlayed = null,
                onShelf = {},
                onPlay = { events += it.name },
                onToggleFavorite = {},
                onTitle = { events += "title ${it.id}" },
                history =
                    HistoryActions(
                        onForgetStation = { gone ->
                            events += "forget ${gone.name}"
                            history = history.copy(stations = history.stations.filter { it.station != gone })
                        },
                        onForgetTitle = { gone ->
                            events += "forget ${gone.id}"
                            history = history.copy(watched = history.watched.filter { it.playable.title != gone })
                        },
                        onClear = { events += "clear" },
                    ),
            )
        }
    }

    @Test
    fun historyIsRemovedRowByRowOnTheSecondPress() {
        showHistory()
        press(listOf(down, ok, right))
        assertFocused("Remove")
        press(listOf(ok))
        assertFocused("Press again")
        press(listOf(ok))
        assertFocused("Remove")
        press(listOf(ok, ok))
        assertFocused("Remove")
        press(listOf(ok, ok, ok, ok))
        assertEquals(
            listOf("title 1", "forget 1", "forget 2", "forget Channel 1", "forget Channel 2"),
            events,
        )
        assertEquals(true, history.isEmpty)
        assertFocused("Favorites")
    }

    @Test
    fun movingAwayCallsOffARemoval() {
        showHistory()
        press(listOf(down, right, ok, down, up, ok))
        assertFocused("Press again")
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun clearingHistoryTakesTwoPresses() {
        showHistory()
        press(listOf(down, right, up))
        assertFocused("Clear all")
        press(listOf(ok))
        assertEquals(emptyList<String>(), events)
        press(listOf(ok))
        assertEquals(listOf("clear"), events)
    }

    private val halfHour = 1_800_000L

    private fun programme(
        title: String,
        start: Int,
        halfHours: Int,
    ) = Programme(title, "About $title", start * halfHour, (start + halfHours) * halfHour)

    private var guide by mutableStateOf(GuideUiState())

    private fun showGuide(days: List<GuideDay> = emptyList()) {
        val rows =
            stations(3).map { GuideRow(it.station, listOf(programme("News", 0, 1), programme("Film", 1, 4))) }
        guide =
            GuideUiState(true, listOf(GuideTab(), GuideTab("US")), GuideTab(), rows, GuideCursor(0, 0, 0), days = days)

        fun move(
            can: Boolean,
            next: GuideCursor,
        ): Boolean {
            if (can) guide = guide.copy(cursor = next)
            return can
        }
        showIn(Place.Guide) {
            val at = guide.cursor
            GuidePlace(
                guide,
                GuideMoves(
                    up = { move(at.row > 0, at.copy(row = at.row - 1)) },
                    down = { move(true, at.copy(row = minOf(at.row + 1, 2))) },
                    left = { move(at.timeMillis > 0, at.copy(timeMillis = 0)) },
                    right = { move(true, at.copy(timeMillis = halfHour)) },
                ),
                onTab = { events += it.group.orEmpty() },
                onRefresh = { events += "refresh" },
                onPlay = { events += it.name },
                onToggleReminder = {
                    val station = guide.row!!.station
                    val programme = guide.selected!!
                    val set = guide.isReminded(station, programme)
                    events += if (set) "cancel" else "remind"
                    val reminder =
                        Reminder(
                            station.preferred.key,
                            station.name,
                            programme.title,
                            programme.startMillis,
                            programme.endMillis,
                        )
                    guide = guide.copy(reminders = if (set) emptyList() else listOf(reminder))
                },
                onDay = {
                    events += "day $it"
                    guide = guide.copy(day = it)
                },
            )
        }
    }

    @Test
    fun theGuideMovesByProgrammeAndLeavesAtItsEdges() {
        showGuide()
        assertFocused("Favorites")
        press(listOf(right, ok, down))
        assertFocused("Channel 1, News")
        press(listOf(right))
        assertFocused("Channel 1, Film")
        press(listOf(down, ok))
        // Film is later, so OK asks whether to be reminded or to watch the channel now.
        assertFocused("Remind me")
        press(listOf(right, ok))
        assertFocused("Channel 2, Film")
        assertEquals(listOf("US", "Channel 2"), events)
        press(listOf(up, up))
        assertFocused("US")
        press(listOf(down, left))
        assertFocused("Channel 1, News")
        press(listOf(left))
        assertFocused("Guide")
    }

    @Test
    fun theDaysAreAboveTheGuideAndOkChoosesOne() {
        val day = 48 * halfHour
        showGuide((0..2).map { GuideDay(it, it * day) })
        press(listOf(up))
        assertFocused("Today")
        compose.onNodeWithText("Today").assertIsSelected()
        press(listOf(right))
        assertFocused("Tomorrow")
        // Moving through the days doesn't jump the guide; OK does.
        assertEquals(emptyList<String>(), events)
        press(listOf(ok))
        assertEquals(listOf("day 1"), events)
        compose.onNodeWithText("Tomorrow").assertIsSelected()
        press(listOf(down, down))
        assertFocused("Channel 1, News")
    }

    @Test
    fun aLaterProgrammeCanBeRemindedOfAndTheReminderCancelled() {
        showGuide()
        press(listOf(down, ok))
        // News is on now: OK plays it.
        assertEquals(listOf("Channel 1"), events)
        press(listOf(right, ok))
        assertFocused("Remind me")
        press(listOf(ok))
        assertFocused("Channel 1, Film")
        compose.onNodeWithContentDescription("Reminders", useUnmergedTree = true).assertExists()
        press(listOf(ok))
        assertFocused("Cancel reminder")
        press(listOf(Key.Back))
        assertFocused("Channel 1, Film")
        press(listOf(ok, ok))
        assertFocused("Channel 1, Film")
        assertEquals(listOf("Channel 1", "remind", "cancel"), events)
        compose.onNodeWithContentDescription("Reminders", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun anUpdateIsOfferedOverHomeAndFocusReturnsWhereItWas() {
        val release =
            AppRelease(VersionName.parse("0.4.0")!!, "Updates, and a fix.", ReleaseFile("https://example.com", 1, ""))
        var update by mutableStateOf(UpdateState())
        showIn(Place.Home) {
            HomePlace(
                HomeUiState(loaded = true, recent = stations(3)),
                onFixture = {},
                onContinue = {},
                onPlay = { _, station -> events += station.name },
                onReminder = {},
                onToggleFavorite = {},
                onTitle = {},
                onBrowse = {},
                onFollow = {},
            )
            if (update.offered) {
                UpdateCard(
                    update,
                    onUpdate = {
                        events += "update"
                        update = update.copy(step = UpdateStep.Downloading(0.42f))
                    },
                    onLater = {
                        events += "later"
                        update = update.copy(offered = false)
                    },
                )
            }
        }
        press(listOf(right))
        assertFocused("Channel 2")
        update = UpdateState(release = release, offered = true)
        assertFocused("Update")
        compose.onNodeWithText("Updates, and a fix.").assertExists()
        press(listOf(ok))
        compose.onNodeWithText("Downloading… 42%").assertExists()
        // The buttons stay put while it downloads, so focus does too.
        assertFocused("Update")
        press(listOf(right))
        assertFocused("Later")
        press(listOf(ok))
        assertFocused("Channel 2")
        update = update.copy(offered = true)
        assertFocused("Update")
        // A real key, through the card's own window, which is what handles Back on a TV.
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        assertFocused("Channel 2")
        assertEquals(listOf("update", "later", "later"), events)
    }

    @Test
    fun aReminderShowsOverTheScreenAndFocusReturnsWhereItWas() {
        var due by mutableStateOf<Reminder?>(null)
        showIn(Place.Home) {
            HomePlace(
                HomeUiState(loaded = true, recent = stations(3)),
                onFixture = {},
                onContinue = {},
                onPlay = { _, station -> events += station.name },
                onReminder = {},
                onToggleFavorite = {},
                onTitle = {},
                onBrowse = {},
                onFollow = {},
            )
            due?.let { reminder ->
                ReminderBanner(
                    reminder,
                    nowMillis = 0,
                    onWatch = { events += "watch ${it.channelName}" },
                    onDismiss = {
                        events += "dismiss"
                        due = null
                    },
                )
            }
        }
        press(listOf(right))
        assertFocused("Channel 2")
        due = Reminder(key(3), "Channel 3", "Final", 60_000, 120_000)
        assertFocused("Watch channel")
        press(listOf(ok, right))
        assertFocused("Dismiss")
        press(listOf(ok))
        assertFocused("Channel 2")
        assertEquals(listOf("watch Channel 3", "dismiss"), events)
    }

    @Test
    fun anEmptyGuideCanBeRefreshed() {
        showIn(Place.Guide) {
            GuidePlace(
                GuideUiState(loaded = true),
                GuideMoves({ false }, { false }, { false }, { false }),
                onTab = {},
                onRefresh = { events += "refresh" },
                onPlay = {},
                onToggleReminder = {},
            )
        }
        assertFocused("Refresh")
        press(listOf(ok))
        assertEquals(listOf("refresh"), events)
    }

    @Test
    fun aGuideThatIsStillLoadingDoesNotGiveFocusToRefresh() {
        var state by mutableStateOf(GuideUiState())
        showIn(Place.Guide) {
            GuidePlace(
                state,
                GuideMoves({ false }, { false }, { false }, { false }),
                onTab = {},
                onRefresh = {},
                onPlay = {},
                onToggleReminder = {},
            )
        }
        compose.mainClock.advanceTimeBy(500)
        val rows = stations(1).map { GuideRow(it.station) }
        state = GuideUiState(true, listOf(GuideTab(), GuideTab("US")), GuideTab(), rows)
        assertFocused("Favorites")
    }

    @Test
    fun comingBackToSettingsLandsWhereTheUserWas() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            ZapitchTheme {
                ShellScreen(Place.Settings, profile, inFront = true, {}, {}) {
                    SettingsPlace(SettingsTopic.Sources, {}) { Sources() }
                }
            }
        }
        compose.waitForIdle()
        press(listOf(down, right, down))
        assertFocused("Edit")
        press(listOf(down))
        assertFocused("Edit")
        press(listOf(up))
        restoration.emulateSavedInstanceStateRestore()
        assertFocused("Edit")
        press(listOf(up))
        assertFocused("Add source")
    }

    /** Settings with [pane], left for another screen while [away]. */
    private fun showSettings(
        away: () -> Boolean,
        inFront: () -> Boolean = { true },
        pane: @Composable () -> Unit,
    ) = show {
        // As navigation does: the screen leaves while another is open, and is built again from what it saved.
        val saved = rememberSaveableStateHolder()
        if (away()) {
            Text("Editor")
        } else {
            saved.SaveableStateProvider("settings") {
                ShellScreen(Place.Settings, profile, inFront(), {}, {}) {
                    SettingsPlace(SettingsTopic.Profiles, {}) { pane() }
                }
            }
        }
    }

    @Test
    fun leftAfterComingBackToASettingReturnsToItsTopic() {
        var away by mutableStateOf(false)
        showSettings({ away }) { ProfilesPane(listOf(profile), {}, { away = true }) }
        val add = compose.activity.getString(R.string.add_profile)
        press(listOf(right, down))
        assertFocused(add)
        press(listOf(ok))
        compose.waitForIdle()
        away = false
        assertFocused(add)
        // It's level with another topic, but Left goes back to the one it belongs to.
        press(listOf(left))
        assertFocused("Profiles")
    }

    @Test
    fun comingBackToAProfileWaitsForTheListToBeRead() {
        var away by mutableStateOf(false)
        showSettings({ away }) {
            val profiles by produceState(emptyList<Profile>()) {
                delay(50)
                value = listOf(profile)
            }
            ProfilesPane(profiles, { away = true }, {})
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText(profile.name).fetchSemanticsNodes().isNotEmpty() }
        press(listOf(right))
        assertFocused(profile.name)
        press(listOf(ok))
        compose.waitForIdle()
        away = false
        compose.waitUntil(5_000) { compose.onAllNodesWithText(profile.name).fetchSemanticsNodes().isNotEmpty() }
        assertFocused(profile.name)
    }

    @Test
    fun focusThatMovesWhileAScreenLeavesIsNotWhereTheUserWas() {
        var away by mutableStateOf(false)
        var inFront by mutableStateOf(true)
        showSettings({ away }, { inFront }) { ProfilesPane(listOf(profile), { inFront = false }, {}) }
        press(listOf(right, ok))
        compose.waitForIdle()
        // As the system does when the next screen takes over.
        press(listOf(left))
        assertFocused("Profiles")
        away = true
        compose.waitForIdle()
        inFront = true
        away = false
        assertFocused(profile.name)
    }

    @Test
    fun bringingAProfileBackKeepsFocusAmongTheProfiles() {
        val me = RemovedChoice(SharedId("m"), "Me", ProfileColor.Sky, daysLeft = 9)
        var removed by mutableStateOf(listOf(me))
        showSettings({ false }) { ProfilesPane(listOf(profile), {}, {}, removed) { removed = emptyList() } }
        press(listOf(right, down, down))
        assertFocused("Bring back Me")
        press(listOf(ok))
        assertFocused(compose.activity.getString(R.string.add_profile))
    }
}
