package app.zapitch.tv

import android.text.format.DateFormat
import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.domain.model.CategoryGroup
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.PictureFit
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.Season
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.playback.KeptLive
import app.zapitch.domain.playback.LivePauseState
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.presentation.catchup.CatchUpUiState
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.groups.GroupSection
import app.zapitch.presentation.guide.NowNext
import app.zapitch.presentation.lock.PinUiState
import app.zapitch.presentation.ondemand.EpisodeItem
import app.zapitch.presentation.ondemand.PlayTarget
import app.zapitch.presentation.ondemand.TitleSearchUiState
import app.zapitch.presentation.ondemand.TitleUiState
import app.zapitch.presentation.ondemand.WatchUiState
import app.zapitch.presentation.pairing.PairingState
import app.zapitch.presentation.player.ChannelStrip
import app.zapitch.presentation.player.PlayerUiState
import app.zapitch.presentation.profile.NewPinStep
import app.zapitch.presentation.profile.ProfileEditorUiState
import app.zapitch.presentation.profile.RemovedChoice
import app.zapitch.presentation.profile.SourceChoice
import app.zapitch.presentation.sleep.SleepChoice
import app.zapitch.presentation.sleep.SleepState
import app.zapitch.presentation.source.SourceEditorUiState
import app.zapitch.presentation.sports.FixtureUiState
import app.zapitch.presentation.sports.TeamChoice
import app.zapitch.tv.player.LiveActions
import app.zapitch.tv.player.LiveControls
import app.zapitch.tv.player.LiveFocus
import app.zapitch.tv.player.LivePauseControls
import app.zapitch.tv.player.PlaybackStatusMessage
import app.zapitch.tv.player.PlayerScreen
import app.zapitch.tv.player.Sleep
import app.zapitch.tv.player.SleepWarning
import app.zapitch.tv.player.VideoOptions
import app.zapitch.tv.player.ondemand.PauseScreen
import app.zapitch.tv.player.ondemand.STARTING_PICTURE
import app.zapitch.tv.player.ondemand.StartingPicture
import app.zapitch.tv.player.ondemand.UpNextCard
import app.zapitch.tv.player.ondemand.WatchScreen
import app.zapitch.tv.player.ondemand.remainingClock
import app.zapitch.tv.player.tvPictures
import app.zapitch.tv.ui.catchup.CatchUpScreen
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.groups.GroupsScreen
import app.zapitch.tv.ui.lock.PinScreen
import app.zapitch.tv.ui.ondemand.TitleScreen
import app.zapitch.tv.ui.ondemand.TitleSearchScreen
import app.zapitch.tv.ui.profile.ProfileEditorScreen
import app.zapitch.tv.ui.profile.ProfilePickerScreen
import app.zapitch.tv.ui.profile.ProfilesPane
import app.zapitch.tv.ui.signin.SignInScreen
import app.zapitch.tv.ui.source.SourceEditorScreen
import app.zapitch.tv.ui.sports.FixtureScreen
import app.zapitch.tv.ui.sports.fixtureRows
import app.zapitch.tv.ui.sports.icon
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Date
import kotlin.math.abs

/** Screens that open on top of the sidebar. */
@RunWith(AndroidJUnit4::class)
class ScreensTest : RemoteTest() {
    private val events = mutableListOf<String>()

    @Test
    fun signInFieldsNeverTrapFocus() {
        show { SignInScreen(Operation.Idle, PairingState.Off, { _, _ -> }, {}) }
        press(List(4) { down })
        assertFocused("Sign in")
        press(listOf(up))
        assertFocused("Password")
    }

    @Test
    fun everySignInMethodShowsItsOwnFields() {
        show { SignInScreen(Operation.Idle, PairingState.Off, { _, _ -> }, {}) }
        assertFocused("Xtream")
        press(listOf(right, ok, down))
        assertFocused("Playlist link")
        press(listOf(up))
        assertFocused("M3U link")
        press(listOf(right, ok, down))
        assertFocused("Portal address")
        press(listOf(down))
        assertFocused("MAC address")
    }

    @Test
    fun anExpiredCodeCanBeRenewedByRemote() {
        show { SignInScreen(Operation.Idle, PairingState.Expired, { _, _ -> }, { events += "renew" }) }
        press(List(2) { down } + listOf(right, ok))
        assertEquals(listOf("renew"), events)
    }

    @Test
    fun countriesCanBeChosenAfterSigningIn() {
        val groups = listOf("US", "UK").map { CategoryGroup(SourceId(1), it, 3, selected = false) }
        show { GroupsScreen(listOf(GroupSection("S", groups)), { events += it.name }, { events += "all" }, {}) }
        assertFocused("Done")
        press(listOf(down, ok, down, ok))
        assertEquals(listOf("all", "US"), events)
    }

    @Test
    fun profilesCanBePicked() {
        val profiles =
            listOf("Me", "Kid").mapIndexed { index, name ->
                Profile(ProfileId(index + 1L), name, ProfileColor.Sky, emptySet())
            }
        show { ProfilePickerScreen(profiles) { events += "${it.value}" } }
        press(listOf(right, ok))
        assertEquals(listOf("2"), events)
    }

    private fun showEditor(state: ProfileEditorUiState) {
        editorState = state
        show {
            ProfileEditorScreen(
                editorState,
                synced = false,
                onRename = {},
                onNextColor = { events += "color" },
                onToggleSource = { events += "source" },
                onToggleKids = { events += "kids" },
                onChoosePin = { events += "pin" },
                onRemovePin = { events += "remove pin" },
                onPinDigit = { events += "$it" },
                onPinDelete = { events += "delete" },
                onCancelPin = { events += "cancel pin" },
                onSave = { events += "save" },
                onRemove = { events += "remove" },
                onKeep = { events += "keep" },
                onConfirmRemove = { events += "really remove" },
            )
        }
    }

    private var editorState by mutableStateOf(ProfileEditorUiState())

    private val editing =
        ProfileEditorUiState(
            loaded = true,
            isNew = false,
            name = "Me",
            sources = listOf(SourceChoice(SourceId(1), "My TV", selected = false)),
        )

    @Test
    fun profileEditorReachesSaveBeforeRemove() {
        showEditor(editing)
        press(List(6) { listOf(down, ok) }.flatten())
        assertEquals(listOf("color", "kids", "pin", "source", "save", "remove"), events)
    }

    @Test
    fun removingAProfileStartsOnKeepingIt() {
        showEditor(editing.copy(name = "Renamed", profile = Profile(ProfileId(1), "Me", ProfileColor.Sky, emptySet())))
        press(List(6) { down })
        editorState = editorState.copy(removeRequested = true)
        compose.waitForIdle()
        compose.onNodeWithText("Remove Me?").assertExists()
        assertFocused("Keep profile")
        press(listOf(ok))
        pressBackInWindow()
        press(listOf(right, ok))
        assertEquals(listOf("keep", "keep", "really remove"), events)
        editorState = editorState.copy(removeRequested = false)
        compose.waitForIdle()
        assertFocused("Remove profile")
    }

    @Test
    fun aRemovedProfileIsBroughtBackFromTheListOfProfiles() {
        val me = Profile(ProfileId(1), "Me", ProfileColor.Sky, emptySet())
        val kid = RemovedChoice(SharedId("k"), "Kid", ProfileColor.Coral, daysLeft = 1)
        show { ProfilesPane(listOf(me), {}, {}, listOf(kid)) { events += it.name } }
        compose.onNodeWithText("1 day left").assertExists()
        // The first press enters the list, which has no focus of its own to start with.
        press(List(3) { down })
        assertFocused("Bring back Kid")
        press(listOf(ok))
        assertEquals(listOf("Kid"), events)
    }

    @Test
    fun theLastProfileRemovedIsBroughtBackFromSigningIn() {
        show {
            SignInScreen(Operation.Idle, PairingState.Off, { _, _ -> }, {}, removed = "Me") { events += "back" }
        }
        press(List(5) { down } + ok)
        assertEquals(listOf("back"), events)
        press(listOf(up))
        assertFocused("Sign in")
    }

    @Test
    fun aPinCanBeRemovedOnlyFromAProfileThatIsNotForKids() {
        showEditor(editing.copy(hasPin = true))
        press(listOf(down, down, down, down, ok))
        assertEquals(listOf("remove pin"), events)
        assertFocused("Remove the PIN")
        editorState = editing.copy(hasPin = true, kids = true)
        compose.waitForIdle()
        compose.onNodeWithText("Remove the PIN").assertDoesNotExist()
        compose.onNodeWithText("Change the PIN").assertExists()
    }

    @Test
    fun aNewPinIsTypedOnAPadThatBackCloses() {
        showEditor(editing.copy(newPin = NewPinStep.Confirm, newPinTyped = 1))
        compose.onNodeWithText("Type the same PIN again").assertExists()
        assertFocused("1")
        press(listOf(ok, Key.Two, right, ok))
        assertEquals(listOf("1", "2", "2"), events)
        pressBackInWindow()
        assertEquals(listOf("1", "2", "2", "cancel pin"), events)
    }

    private var pinState by mutableStateOf(PinUiState())

    private fun showPin(state: PinUiState) {
        pinState = state
        show {
            PinScreen(
                Profile(ProfileId(1), "Kid", ProfileColor.Sky, emptySet(), hasPin = true, kids = true),
                pinState,
                onDigit = { events += "$it" },
                onDelete = { events += "delete" },
                onForgot = { events += "forgot" },
                onRecover = { events += "recover $it" },
            )
        }
    }

    @Test
    fun aPinIsTypedOnThePadOrWithNumberKeysAndForgettingItIsOneButtonAway() {
        showPin(PinUiState(typed = 0, canRecover = true))
        compose.onNodeWithText("PIN for Kid").assertExists()
        assertFocused("1")
        // 0 is under 8, beside the button that deletes a digit.
        press(listOf(ok, Key.Seven, right, down, down, down, ok))
        assertEquals(listOf("1", "7", "0"), events)
        press(listOf(left, left, left))
        assertFocused("Forgot PIN")
        press(listOf(ok))
        assertEquals("forgot", events.last())
    }

    @Test
    fun aWrongPinSaysHowManyTriesAreLeftAndAWaitCountsDown() {
        showPin(PinUiState(triesLeft = 2))
        compose.onNodeWithText("Wrong PIN. 2 more tries before a wait.").assertExists()
        pinState = PinUiState(waitSeconds = 75)
        compose.waitForIdle()
        compose.onNodeWithText("Too many wrong PINs. Try again in 1:15.").assertExists()
    }

    @Test
    fun aForgottenPinTakesTheProviderPasswordAndNumberKeysTypeIntoIt() {
        showPin(PinUiState(canRecover = true, recovering = true, wrongPassword = true))
        compose.onNodeWithText("That isn't the password of this profile's sources.").assertExists()
        assertFocused("Provider password")
        // The pad is gone, so number keys don't type a PIN.
        press(listOf(Key.One))
        assertEquals(emptyList<String>(), events)
        press(listOf(down, ok))
        assertEquals(listOf("recover "), events)
    }

    @Test
    fun aFixtureOffersItsChannelsAndTeams() {
        val fixture =
            Fixture("1", "Home – Away", listOf("Home", "Away"), Sport.Soccer, null, listOf(channel(1), channel(2)))
        val state = FixtureUiState(fixture, listOf(TeamChoice("Home", false), TeamChoice("Away", true)))
        show { FixtureScreen(state, onPlay = { events += it.name }, onToggleTeam = { events += it.name }) }
        assertFocused("Channel 1")
        press(listOf(down, ok, up, up, ok))
        assertEquals(listOf("Channel 2", "Home"), events)
    }

    @Test
    fun eventsShowTheirChannelsLogoAndTitlesLineUpWithoutOne() {
        val withLogo = channel(1).copy(logoUrl = "http://logo.invalid/1.png")
        val fixtures =
            listOf(
                Fixture("1", "Home – Away", listOf("Home", "Away"), Sport.Soccer, null, listOf(withLogo)),
                Fixture("2", "North – South", listOf("North", "South"), Sport.Soccer, null, listOf(channel(2))),
            )
        show { LazyColumn { fixtureRows(fixtures, followed = { false }, showDates = false, onOpen = {}) } }
        val left = { title: String -> compose.onNodeWithText(title).getUnclippedBoundsInRoot().left }
        assertEquals(left("Home – Away"), left("North – South"))
    }

    @Test
    fun everySportHasItsOwnIcon() {
        assertEquals(
            Sport.entries.size,
            Sport.entries
                .map { it.icon }
                .toSet()
                .size,
        )
    }

    private val show = Title(TitleKey(SourceId(1), TitleKind.Show, 1), "The Show")
    private val episodes = (1..3).map { Episode(it.toLong(), 1, it, "Part $it", "mkv") }

    private fun showState(
        resumes: Progress? = null,
        loading: Operation = Operation.Done,
    ) = TitleUiState(
        title = show,
        details = TitleDetails("Plot", seasons = listOf(Season(1, episodes), Season(2, episodes))),
        loading = loading,
        target = PlayTarget(episodes[1], resumes),
        season = 1,
        episodes = episodes.map { EpisodeItem(it, null) },
    )

    private fun showTitle(state: TitleUiState) =
        show {
            TitleScreen(
                state,
                onPlay = { episode, over -> events += "${episode?.id} $over" },
                onToggleMyList = { events += "list" },
                onForget = { events += "forget" },
                onSeason = { events += "season $it" },
                onRetry = { events += "retry" },
                onTitle = { events += "open ${it.name}" },
            )
        }

    @Test
    fun aTitleLoadingShowsPlaceholdersAndItsButtonsBarelyMoveWhenPlayComes() {
        var state by mutableStateOf(TitleUiState(title = show, loading = Operation.Running))
        show {
            TitleScreen(
                state,
                onPlay = { episode, over -> events += "${episode?.id} $over" },
                onToggleMyList = { events += "list" },
                onForget = {},
                onSeason = {},
                onRetry = {},
                onTitle = {},
            )
        }
        awaitDescribed("Loading…")
        compose.onNodeWithText("Loading…").assertDoesNotExist()
        val myList = compose.onNode(hasContentDescription("Add to my list"))
        val before = myList.getUnclippedBoundsInRoot().left
        state = showState()
        compose.onNodeWithContentDescription("Loading…").assertDoesNotExist()
        assertFocused("S1 E2")
        compose.waitForIdle()
        // Play's width depends on what it says; without its place held, My list would move the whole of it.
        val moved = (myList.getUnclippedBoundsInRoot().left - before).value
        assertTrue("My list moved $moved dp", abs(moved) <= 16f)
        press(listOf(ok))
        assertEquals(listOf("2 false"), events)
    }

    @Test
    fun aShowStartsAtWhatIsNextAndOffersTheRest() {
        showTitle(showState(Progress(60_000, 100_000)))
        assertFocused("Resume S1 E2")
        press(listOf(ok, right, ok, right, ok))
        assertEquals(listOf("2 false", "2 true", "list"), events)
        press(listOf(down, down, ok))
        assertEquals("1 false", events.last())
        press(listOf(up, right, ok))
        assertEquals("season 2", events.last())
    }

    @Test
    fun episodesAreARowAndCreditsShowWhenKnown() {
        val details = showState().details!!.copy(director = "A Director", cast = "One, Two")
        showTitle(showState().copy(details = details))
        compose.onNodeWithText("Directed by A Director").assertExists()
        compose.onNodeWithText("With One, Two").assertExists()
        press(listOf(down, down, right, right, ok))
        assertEquals(listOf("3 false"), events)
        // Back up to the buttons, and down again to the episode left.
        press(listOf(up, up, down, down, ok))
        assertEquals("3 false", events.last())
    }

    @Test
    fun aLongNameStaysOnScreenAndMoreInfoShowsTheWholePlot() {
        val plot = (1..80).joinToString(" ") { "Word$it" }
        val long = show.copy(name = "The Countess Of Monte Cristo (FRENCH MULTI SUBTITLES)")
        val details = showState().details!!.copy(plot = plot, director = "A Director")
        showTitle(showState().copy(title = long, details = details))
        assertFocused("S1 E2")
        assertTrue(compose.onNodeWithText(long.name).getUnclippedBoundsInRoot().top >= 0.dp)
        press(listOf(right, right))
        assertFocused("More info")
        press(listOf(ok))
        // The card has all of it, with the credits; the page keeps its own copy, cut short.
        compose.onNodeWithText("$plot\n\nDirected by A Director", substring = true).assertExists()
        pressBackInWindow()
        assertFocused("More info")
        // Down to the episodes and back: the name stays where it was.
        val top = compose.onNodeWithText(long.name).getUnclippedBoundsInRoot().top
        press(listOf(down, down))
        assertEquals(top, compose.onNodeWithText(long.name).getUnclippedBoundsInRoot().top)
        press(listOf(up, up))
        // Back on the button the user left.
        assertFocused("More info")
        assertEquals(top, compose.onNodeWithText(long.name).getUnclippedBoundsInRoot().top)
    }

    private val similar = (1L..4).map { Title(TitleKey(SourceId(1), TitleKind.Show, 10 + it), "Like $it") }

    @Test
    fun moreLikeThisComesUpUnderTheNameAndOpensATitle() {
        showTitle(showState().copy(similar = similar))
        assertFocused("S1 E2")
        val top = compose.onNodeWithText(show.name).getUnclippedBoundsInRoot().top
        // The seasons, the episodes, then more like this, at the poster below the episode.
        press(listOf(down, down, down))
        val poster = isFocused() and hasText("Like ", substring = true)
        compose.waitUntil { compose.onAllNodes(poster).fetchSemanticsNodes().size == 1 }
        assertEquals(top, compose.onNodeWithText(show.name).getUnclippedBoundsInRoot().top)
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        assertTrue(compose.onNode(poster).getUnclippedBoundsInRoot().bottom <= root.bottom)
        press(listOf(ok))
        assertTrue(events.single().startsWith("open Like "))
        press(listOf(up, up, up))
        assertFocused("S1 E2")
        assertEquals(top, compose.onNodeWithText(show.name).getUnclippedBoundsInRoot().top)
    }

    @Test
    fun comingBackFromASimilarTitleLandsOnItsPoster() {
        var away by mutableStateOf(false)
        show {
            val states = rememberSaveableStateHolder()
            if (away) {
                TvRow("Away", {})
            } else {
                states.SaveableStateProvider("title") {
                    TitleScreen(
                        showState().copy(similar = similar),
                        onPlay = { _, _ -> },
                        onToggleMyList = {},
                        onForget = {},
                        onSeason = {},
                        onRetry = {},
                        onTitle = { away = true },
                    )
                }
            }
        }
        assertFocused("S1 E2")
        val top = compose.onNodeWithText(show.name).getUnclippedBoundsInRoot().top
        press(listOf(down, down, down, right))
        val poster = isFocused() and hasText("Like ", substring = true)
        compose.waitUntil { compose.onAllNodes(poster).fetchSemanticsNodes().size == 1 }
        val left =
            compose
                .onNode(poster)
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .first()
                .text
        press(listOf(ok))
        compose.waitUntil { away }
        compose.onNodeWithText("Away").assertExists()
        away = false
        assertFocused(left)
        assertEquals(top, compose.onNodeWithText(show.name).getUnclippedBoundsInRoot().top)
    }

    @Test
    fun aMovieGoesFromItsButtonsStraightToMoreLikeThis() {
        val movie = Title(TitleKey(SourceId(1), TitleKind.Movie, 2), "The Film")
        showTitle(
            TitleUiState(
                title = movie,
                details = TitleDetails("Plot"),
                loading = Operation.Done,
                target = PlayTarget(null, null),
                similar = similar,
            ),
        )
        assertFocused("Play")
        press(listOf(down, ok))
        assertEquals(listOf("open Like 1"), events)
        compose.onNodeWithText("More like this").assertExists()
    }

    @Test
    fun aWatchedTitleCanBeRemovedFromHistory() {
        showTitle(showState().copy(inHistory = true))
        press(listOf(right, right))
        assertFocused("Remove from history")
        press(listOf(ok))
        assertEquals(emptyList<String>(), events)
        press(listOf(ok))
        assertEquals(listOf("forget"), events)
    }

    @Test
    fun aTitleThatCannotLoadCanBeTriedAgain() {
        showTitle(
            showState(
                loading = Operation.Failed(UiError.Unreachable),
            ).copy(target = null, details = null, episodes = emptyList()),
        )
        assertFocused("Try again")
        press(listOf(ok))
        assertEquals(listOf("retry"), events)
    }

    @Test
    fun loadingIsARingAndReconnectingSaysSo() {
        var status by mutableStateOf<PlaybackStatus>(PlaybackStatus.Loading)
        show { PlaybackStatusMessage(status, error = null) }
        compose.onNodeWithContentDescription("Loading…").assertExists()
        compose.onNodeWithText("Loading…").assertDoesNotExist()
        status = PlaybackStatus.Reconnecting(2)
        compose.onNodeWithText("Reconnecting… (2)").assertExists()
        status = PlaybackStatus.Playing
        compose.onNodeWithContentDescription("Loading…").assertDoesNotExist()
    }

    @Test
    fun theTimeLeftCountsDownAndNeverGoesBelowZero() {
        assertEquals("-09:18", remainingClock(positionMillis = 38_000, durationMillis = 596_000))
        assertEquals("-1:00:00", remainingClock(positionMillis = 0, durationMillis = 3_600_000))
        assertEquals("-00:00", remainingClock(positionMillis = 600_000, durationMillis = 596_000))
    }

    @Test
    fun theTitleIsOnTopAndTheControlsAreBelowIt() {
        showPlayer(next = null)
        val middle = compose.onRoot().getUnclippedBoundsInRoot().run { (top + bottom) / 2 }
        assertTrue(compose.onNodeWithText("The Show").getUnclippedBoundsInRoot().bottom < middle)
        assertTrue(compose.onNodeWithContentDescription("Position").getUnclippedBoundsInRoot().top > middle)
        // Nothing has loaded, so its length isn't known.
        compose.onNodeWithText("-00:00").assertDoesNotExist()
    }

    @Test
    fun upNextCountsDownAndOffersToPlayNowOrKeepWatching() {
        show {
            val playNow = remember { FocusRequester() }
            LaunchedEffect(Unit) { playNow.requestFocus() }
            UpNextCard(
                next = episodes[1],
                countdownMillis = 6_200,
                playFocus = playNow,
                onPlay = { events += "play" },
                onDismiss = { events += "dismiss" },
            )
        }
        compose.onNodeWithText("Starts in 7 s").assertExists()
        assertFocused("Play now")
        press(listOf(ok))
        press(listOf(right))
        assertFocused("Keep watching")
        press(listOf(ok))
        assertEquals(listOf("play", "dismiss"), events)
    }

    @Test
    fun withoutAutoplayUpNextHasNoCountdown() {
        show {
            UpNextCard(episodes[1], countdownMillis = null, remember { FocusRequester() }, onPlay = {}, onDismiss = {})
        }
        compose.onNodeWithText("Starts in", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Up next").assertExists()
    }

    @Test
    fun aPictureHoldsThePlaceOfAVideoUntilItStarts() {
        var starting by mutableStateOf(true)
        show { StartingPicture("http://127.0.0.1:1/wide.jpg", visible = starting) }
        compose.onNodeWithTag(STARTING_PICTURE).assertExists()
        starting = false
        compose.waitForIdle()
        compose.onNodeWithTag(STARTING_PICTURE).assertDoesNotExist()
    }

    private fun showPlayer(
        next: Episode?,
        seasons: List<Season> = emptyList(),
        videoOptions: () -> VideoOptions = { VideoOptions() },
    ) = show {
        WatchScreen(
            WatchUiState(name = "The Show", episode = episodes[0], next = next, seasons = seasons),
            onProgress = { _, _ -> },
            onEnded = {},
            onNext = { events += "next" },
            onReload = {},
            onExit = { events += "exit" },
            videoOptions = videoOptions(),
            sleep = Sleep(),
            onEpisode = { events += it.name },
        )
    }

    @Test
    fun theEpisodesOpenAtTheOnePlayingAndPlayAnother() {
        showPlayer(next = episodes[1], seasons = listOf(Season(1, episodes)))
        assertFocused("Pause")
        press(listOf(right, right, right))
        assertFocused("More")
        press(listOf(ok))
        assertFocused("Start over")
        press(listOf(down))
        assertFocused("Episodes")
        press(listOf(ok))
        assertFocused("Part 1")
        compose.onNodeWithText("Now playing").assertExists()
        press(listOf(right, right, ok))
        assertEquals(listOf("Part 3"), events)
        assertFocused("Pause")
    }

    @Test
    fun backClosesTheEpisodesOnMore() {
        showPlayer(next = episodes[1], seasons = listOf(Season(1, episodes)))
        press(listOf(right, right, right, ok, down, ok))
        assertFocused("Part 1")
        pressBack()
        // What More opens goes back to More.
        assertFocused("More")
        // Choosing the episode playing only closes the row.
        press(listOf(ok, down, ok, ok))
        assertEquals(emptyList<String>(), events)
        assertFocused("Pause")
    }

    @Test
    fun aMovieHasNoEpisodes() {
        showPlayer(next = null)
        press(listOf(right, right, ok))
        assertFocused("Start over")
        compose.onNodeWithText("Episodes").assertDoesNotExist()
    }

    @Test
    fun theNextEpisodeIsAButtonInTheRow() {
        showPlayer(next = episodes[1])
        assertFocused("Pause")
        press(listOf(right, right))
        assertFocused("Next episode · S1 E2")
        press(listOf(ok))
        assertEquals(listOf("next"), events)
    }

    @Test
    fun everyPlayerButtonIsReachableAndPauseKeepsFocus() {
        showPlayer(next = null)
        assertFocused("Pause")
        press(listOf(ok))
        assertFocused("Play")
        press(listOf(left))
        assertFocused("Back 10 s")
        press(listOf(up))
        assertFocused("Position")
        press(listOf(ok, down, right))
        assertFocused("Pause")
        // Only what everyone uses is in the row; the rest is in More.
        press(List(4) { right })
        assertFocused("More")
        compose.onNodeWithContentDescription("Start over").assertDoesNotExist()
        press(listOf(ok, down))
        assertFocused("Speed")
        compose.onNodeWithText("Normal").assertExists()
        // It stays open, so the next press goes on to the next speed.
        press(listOf(ok))
        compose.onNodeWithText("1.25×").assertExists()
        press(listOf(ok))
        compose.onNodeWithText("1.5×").assertExists()
        press(listOf(down))
        assertFocused("Picture")
        press(listOf(down))
        assertFocused("Sleep timer")
        pressBack()
        assertFocused("More")
        // Nothing plays in a test, so the controls stay and Back leaves.
        pressBack()
        assertEquals(listOf("exit"), events)
    }

    @Test
    fun theVideoTakesOneOkForOneAction() {
        showPlayer(next = null)
        assertFocused("Pause")
        press(listOf(up, up))
        // The controls are hidden now, so OK pauses and shows them.
        press(listOf(ok))
        assertFocused("Play")
    }

    @Test
    fun aLongPauseSaysWhatIsPlayingUntilAKeyIsPressed() {
        show {
            WatchScreen(
                WatchUiState(name = "The Film", details = TitleDetails("A plot to remember.")),
                onProgress = { _, _ -> },
                onEnded = {},
                onNext = {},
                onReload = {},
                onExit = { events += "exit" },
                videoOptions = VideoOptions(),
                sleep = Sleep(),
            )
        }
        assertFocused("Pause")
        press(listOf(ok))
        assertFocused("Play")
        compose.onNodeWithText("A plot to remember.").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(9_000)
        compose.onNodeWithText("A plot to remember.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Play").assertDoesNotExist()
        press(listOf(down))
        assertFocused("Play")
        compose.onNodeWithText("A plot to remember.").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(9_000)
        // One press goes on, as it does over the video.
        press(listOf(ok))
        assertFocused("Pause")
        press(listOf(ok))
        compose.mainClock.advanceTimeBy(9_000)
        pressBack()
        assertEquals(listOf("exit"), events)
    }

    @Test
    fun pauseScreenSaysHowLongIsLeftForAnEpisode() {
        show {
            PauseScreen(
                WatchUiState(
                    name = "The Show",
                    episode = episodes[0].copy(plot = "Its own plot."),
                    details = TitleDetails("The show."),
                ),
                positionMillis = 600_000,
                durationMillis = 3_000_000,
                speed = 1f,
            )
        }
        compose.onNodeWithText("Its own plot.").assertIsDisplayed()
        compose.onNodeWithText("40 min left", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Ends at", substring = true).assertIsDisplayed()
    }

    @Test
    fun liveControlsHaveAStarAndMoreWhileUpAndDownChangeChannel() {
        val variants = listOf(channel(1), channel(2).copy(archiveDays = 3))
        show {
            PlayerScreen(
                PlayerUiState(Station("Channel 1", variants, variants[0]), variants[0]),
                onNext = { events += "up" },
                onPrevious = { events += "down" },
                onLastChannel = { events += "last" },
                onQuality = { events += it.name },
                onToggleFavorite = { events += "star" },
                channels = flowOf(emptyList()),
                onChoose = {},
                onToggleFavoriteOf = {},
                onCatchUp = { _, recorded -> events += "catch up ${recorded.name}" },
                player = null,
                videoOptions = VideoOptions(),
                sleep = Sleep(),
            )
        }
        press(listOf(ok))
        assertFocused("Add to favorites")
        assertEquals(emptyList<String>(), events)
        press(listOf(ok, right))
        assertFocused("More")
        press(listOf(ok))
        assertFocused("Catch up")
        press(listOf(ok))
        // Each choice closes More, so the controls come back with OK.
        press(listOf(ok, right, ok, down, down, down, down))
        press(listOf(ok))
        assertEquals(listOf("star", "catch up Channel 2", "Channel 2"), events)
        press(listOf(up, down))
        assertEquals(listOf("up", "down"), events.takeLast(2))
    }

    @Test
    fun liveIsPausedAndGoneBackInAndLiveReturnsWithFocusStayingInTheRow() {
        var paused by mutableStateOf(false)
        var kept by mutableStateOf(KeptLive(0, 600_000, 600_000))
        show {
            val focus = remember { LiveFocus().apply { landing = play } }
            LiveControls(
                Station("Channel 1", listOf(channel(1)), channel(1)),
                channel(1),
                favorite = false,
                guide = NowNext(),
                focus = focus,
                actions =
                    LiveActions(
                        onChannels = {},
                        onToggleFavorite = {},
                        onMore = {},
                        onHide = { events += "hide" },
                    ),
                pause =
                    LivePauseControls(
                        LivePauseState(available = true, paused = paused, rewindable = true),
                        kept = { kept },
                        onPlayPause = { paused = !paused },
                        onSkip = { forward, repeats ->
                            kept = kept.copy(positionMillis = kept.skip(kept.positionMillis, repeats, forward))
                        },
                        onLive = { kept = kept.copy(positionMillis = kept.newestMillis) },
                    ),
            )
            LaunchedEffect(Unit) { focus.play.requestFocus() }
        }
        assertFocused("Pause")
        press(listOf(ok))
        assertFocused("Play")
        press(listOf(ok, left))
        assertFocused("Back 10 s")
        press(listOf(ok, ok))
        compose.onNodeWithText("00:20 behind live").assertExists()
        // On the line, left and right move through what's kept.
        press(listOf(up))
        assertFocused("Position")
        press(listOf(left, left, right))
        compose.onNodeWithText("00:30 behind live").assertExists()
        press(listOf(down, right, right, right))
        assertFocused("Live")
        press(listOf(ok))
        // Live goes away once pressed, and focus goes to its neighbour rather than nowhere.
        assertFocused("Pause")
        compose.onNodeWithText("behind live", substring = true).assertDoesNotExist()
        press(listOf(up, up))
        assertEquals(listOf("hide"), events)
    }

    @Test
    fun withTheControlsOpenDownReachesTheFavoritesAndOnlyTheChannelKeysZap() {
        val items = stations(4)
        show {
            PlayerScreen(
                PlayerUiState(items[1].station, channel(2)),
                onNext = { events += "up" },
                onPrevious = { events += "down" },
                onLastChannel = {},
                onQuality = {},
                onToggleFavorite = {},
                channels = flowOf(items),
                onChoose = {},
                onToggleFavoriteOf = {},
                onCatchUp = { _, _ -> },
                player = null,
                videoOptions = VideoOptions(),
                sleep = Sleep(),
                strip = flowOf(ChannelStrip(stations = items)),
                onChooseAmong = { station, among -> events += "chose ${station.name} of ${among.size}" },
            )
        }
        // Watching, they change channel, and the strip isn't in the way.
        press(listOf(up, down))
        assertEquals(listOf("up", "down"), events)
        compose.onNodeWithText("Favorites").assertDoesNotExist()
        press(listOf(ok, down))
        // It starts on the channel playing.
        assertFocused("Channel 2")
        press(listOf(up))
        assertFocused("Add to favorites")
        press(listOf(down, right))
        assertFocused("Channel 3")
        assertEquals(2, events.size)
        press(listOf(Key.ChannelUp))
        assertEquals("up", events.last())
        press(listOf(ok, down, right, ok))
        assertEquals("chose Channel 3 of 4", events.last())
        // Choosing closes the controls, so up changes channel again.
        press(listOf(up))
        assertEquals("up", events.last())
    }

    private fun showNumbered(state: PlayerUiState) {
        show {
            PlayerScreen(
                state,
                onNext = {},
                onPrevious = {},
                onLastChannel = {},
                onQuality = {},
                onToggleFavorite = {},
                channels = flowOf(emptyList()),
                onChoose = {},
                onToggleFavoriteOf = {},
                onCatchUp = { _, _ -> },
                player = null,
                videoOptions = VideoOptions(),
                sleep = Sleep(),
                onTune = { number ->
                    events += "tune $number"
                    number <= 2
                },
            )
        }
    }

    @Test
    fun numberKeysGoToAFavoriteAtOnceWhenNoOtherNumberCouldFollow() {
        val station = Station("Channel 1", listOf(channel(1)), channel(1))
        // Its own number is shown too, so it's one the test doesn't type.
        showNumbered(PlayerUiState(station, channel(1), number = 5, favoriteCount = 12))
        press(listOf(Key.One, Key.Two))
        assertEquals(listOf("tune 12"), events)
        compose.onNodeWithText("No favorite 12").assertExists()
        // 1 could still become 10, 11 or 12, so it waits for another digit first.
        press(listOf(Key.One))
        compose.onNodeWithText("1").assertExists()
        compose.waitUntil(5_000) { events.size == 2 }
        assertEquals("tune 1", events.last())
    }

    @Test
    fun theNumberPadIsInMoreForRemotesWithoutDigits() {
        val station = Station("Channel 1", listOf(channel(1)), channel(1))
        showNumbered(PlayerUiState(station, channel(1), number = 1, favoriteCount = 12))
        press(listOf(ok, right, ok))
        assertFocused("Favorite number")
        press(listOf(ok))
        assertFocused("1")
        press(listOf(right, ok, down, down, down))
        assertFocused("0")
        press(listOf(right))
        assertFocused("Go")
        // It waits for Go, however long moving to it takes.
        assertEquals(emptyList<String>(), events)
        press(listOf(ok))
        assertEquals(listOf("tune 2"), events)
        // Back leaves the pad without going anywhere, and returns to More, which opened it.
        press(listOf(ok, right, ok, ok, ok))
        pressBack()
        assertFocused("More")
        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
        assertEquals(listOf("tune 2"), events)
    }

    @Test
    fun theSleepTimerIsOneRowInMoreThatSaysWhenPlaybackStops() {
        val programme = Programme("News", null, 0, 1_800_000)
        val station = Station("Channel 1", listOf(channel(1)), channel(1))
        var sleep by mutableStateOf(SleepState())
        show {
            PlayerScreen(
                PlayerUiState(station, channel(1), guide = NowNext(now = programme)),
                onNext = {},
                onPrevious = {},
                onLastChannel = {},
                onQuality = {},
                onToggleFavorite = {},
                channels = flowOf(emptyList()),
                onChoose = {},
                onToggleFavoriteOf = {},
                onCatchUp = { _, _ -> },
                player = null,
                videoOptions = VideoOptions(),
                sleep =
                    Sleep(sleep) { endsAt ->
                        events += "sleep until $endsAt"
                        sleep = SleepState(SleepChoice.Minutes30, endsAtMillis = 3_600_000)
                    },
            )
        }
        press(listOf(ok, right, ok, down))
        assertFocused("Sleep timer")
        compose.onNodeWithText("Off").assertExists()
        press(listOf(ok))
        // It knows when the programme ends, to offer stopping then.
        assertEquals(listOf("sleep until 1800000"), events)
        val time = DateFormat.getTimeFormat(compose.activity).format(Date(3_600_000))
        // More stays open, so another press picks the next time.
        assertFocused("Sleep timer")
        compose.onNodeWithText(compose.activity.getString(R.string.sleep_stops_at, time)).assertExists()
    }

    @Test
    fun thePictureIsChosenInMoreOnLiveTvWhichStaysOpen() {
        var picture by mutableStateOf(PictureFit.Whole)
        show {
            PlayerScreen(
                PlayerUiState(Station("Channel 1", listOf(channel(1)), channel(1)), channel(1)),
                onNext = {},
                onPrevious = {},
                onLastChannel = {},
                onQuality = {},
                onToggleFavorite = {},
                channels = flowOf(emptyList()),
                onChoose = {},
                onToggleFavoriteOf = {},
                onCatchUp = { _, _ -> },
                player = null,
                videoOptions = VideoOptions(picture) { picture = tvPictures[tvPictures.indexOf(picture) + 1] },
                sleep = Sleep(),
            )
        }
        press(listOf(ok, right, ok))
        assertPictureIsChosenInMore()
        assertEquals(PictureFit.FourThree, picture)
    }

    @Test
    fun thePictureIsChosenInMoreOnATitleWhichStaysOpen() {
        var picture by mutableStateOf(PictureFit.Whole)
        showPlayer(next = null) {
            VideoOptions(picture) { picture = tvPictures[tvPictures.indexOf(picture) + 1] }
        }
        press(listOf(right, right, ok, down, down))
        assertPictureIsChosenInMore()
        assertEquals(PictureFit.FourThree, picture)
    }

    private fun assertPictureIsChosenInMore() {
        listOf("Whole", "Fill the screen", "Stretch", "4:3").forEachIndexed { index, choice ->
            if (index > 0) press(listOf(ok))
            assertFocused("Picture")
            compose.onNodeWithText(choice).assertExists()
        }
    }

    @Test
    fun theSleepTimerWarnsAMinuteBeforeAndCanBeTurnedOff() {
        var warning by mutableStateOf(false)
        show {
            Box(Modifier.fillMaxSize().focusable()) {
                if (warning) SleepWarning(onKeepWatching = { events += "keep watching" })
            }
        }
        warning = true
        assertFocused("Keep watching")
        press(listOf(ok))
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
        assertEquals(listOf("keep watching", "keep watching"), events)
    }

    @Test
    fun theLastChannelIsInMoreOrOneKeyAway() {
        val station = Station("Channel 1", listOf(channel(1)), channel(1))
        var state by mutableStateOf(PlayerUiState(station, channel(1)))
        show {
            PlayerScreen(
                state,
                onNext = {},
                onPrevious = {},
                onLastChannel = { events += "last" },
                onQuality = {},
                onToggleFavorite = {},
                channels = flowOf(emptyList()),
                onChoose = {},
                onToggleFavoriteOf = {},
                onCatchUp = { _, _ -> },
                player = null,
                videoOptions = VideoOptions(),
                sleep = Sleep(),
            )
        }
        press(listOf(ok))
        assertFocused("Add to favorites")
        // Nothing to go back to yet, so More has no row for it.
        press(listOf(right, ok))
        assertFocused("Picture")
        pressBack()
        assertFocused("More")
        state = state.copy(last = Station("Channel 9", listOf(channel(9)), channel(9)))
        press(listOf(ok))
        assertFocused("Back to Channel 9")
        press(listOf(ok))
        press(listOf(Key.LastChannel))
        assertEquals(listOf("last", "last"), events)
    }

    @Test
    fun theChannelListOpensOnThePlayingChannelAndUpAndDownMoveInIt() {
        val items = stations(4)
        show {
            PlayerScreen(
                PlayerUiState(items[1].station, channel(2)),
                onNext = { events += "up" },
                onPrevious = { events += "down" },
                onLastChannel = {},
                onQuality = {},
                onToggleFavorite = {},
                channels = flowOf(items),
                onChoose = { events += "chose ${it.name}" },
                onToggleFavoriteOf = {},
                onCatchUp = { _, _ -> },
                player = null,
                videoOptions = VideoOptions(),
                sleep = Sleep(),
            )
        }
        press(listOf(ok, left))
        assertFocused("Channels")
        press(listOf(ok))
        assertFocused("Channel 2")
        press(listOf(down))
        assertFocused("Channel 3")
        assertEquals(emptyList<String>(), events)
        pressBack()
        // Back to the button that opened it.
        assertFocused("Channels")
        press(listOf(ok, up, ok))
        assertEquals(listOf("chose Channel 1"), events)
    }

    @Test
    fun aTitleSearchRunningShowsPlaceholderPostersThenWhatItFound() {
        var state by mutableStateOf(TitleSearchUiState(text = "title", searching = true))
        show {
            TitleSearchScreen(
                kind = TitleKind.Movie,
                category = "Drama",
                state = state,
                onSearch = {},
                onScope = {},
                onDownload = {},
                onOpen = { events += it.name },
            )
        }
        awaitDescribed("Searching")
        compose.onNodeWithText("Nothing found").assertDoesNotExist()
        press(listOf(down, down))
        // Placeholders can't take focus: it stays on the scopes above them.
        assertFocused("All movies")
        state =
            TitleSearchUiState(
                text = "title",
                titles = listOf(Title(TitleKey(SourceId(1), TitleKind.Movie, 1), "Title 1")),
            )
        compose.onNodeWithContentDescription("Searching").assertDoesNotExist()
        press(listOf(down, ok))
        assertEquals(listOf("Title 1"), events)
    }

    @Test
    fun titleSearchGoesFromTextToScopeToDownloadToPosters() {
        val found = (1L..20L).map { Title(TitleKey(SourceId(1), TitleKind.Movie, it), "Title $it") }
        var state by mutableStateOf(TitleSearchUiState(titles = found, hasEverything = false))
        show {
            TitleSearchScreen(
                kind = TitleKind.Movie,
                category = "Drama",
                state = state,
                onSearch = {},
                onScope = { state = state.copy(scope = it) },
                onDownload = {
                    events += "download"
                    state = state.copy(download = Operation.Running)
                },
                onOpen = { events += it.name },
            )
        }
        assertFocused("Search")
        press(listOf(down))
        // The nearer of the two.
        assertFocused("All movies")
        press(listOf(left))
        assertFocused("Drama")
        press(listOf(right, ok))
        assertFocused("All movies")
        press(listOf(right))
        assertFocused("Get the full list (large download)")
        press(listOf(ok, ok))
        assertFocused("Get the full list (large download)")
        state = state.copy(download = Operation.Done, hasEverything = true)
        assertFocused("Refresh")
        press(listOf(down, ok))
        assertEquals("download", events.first())
        assertEquals(2, events.size)
        assertEquals(true, events.last().startsWith("Title"))
    }

    @Test
    fun aSourceIsEditedFromTopToBottom() {
        show {
            SourceEditorScreen(
                SourceEditorUiState(loaded = true, name = "Mine", address = "http://tv.example"),
                onRename = {},
                onReaddress = {},
                onAddGuide = { false },
                onRemoveGuide = {},
                onSave = { events += "save" },
            )
        }
        assertFocused("Mine")
        press(listOf(down))
        assertFocused("http://tv.example")
        press(listOf(down))
        assertFocused("Add a guide address (XMLTV)")
        press(listOf(down, ok))
        assertEquals(listOf("save"), events)
        press(listOf(up, up, up))
        assertFocused("Mine")
    }

    @Test
    fun aGuideIsRemovedOnTheSecondPressAndNeverFirst() {
        var state by mutableStateOf(
            SourceEditorUiState(loaded = true, name = "Mine", guides = listOf("http://a.example", "http://b.example")),
        )
        show {
            SourceEditorScreen(
                state,
                onRename = {},
                onReaddress = {},
                onAddGuide = { false },
                onRemoveGuide = { removed ->
                    events += removed
                    state = state.copy(guides = state.guides - removed)
                },
                onSave = {},
            )
        }
        assertFocused("Mine")
        press(listOf(down))
        assertFocused("Remove")
        press(listOf(ok))
        assertFocused("Press again")
        assertEquals(emptyList<String>(), events)
        press(listOf(ok))
        assertEquals(listOf("http://a.example"), events)
    }

    private fun recording(
        title: String,
        hoursAgo: Int,
    ) = System.currentTimeMillis().let { now ->
        val start = now - hoursAgo * 3_600_000L
        Programme(title, "About $title", start, start + 1_800_000)
    }

    @Test
    fun catchUpStartsAtTheNewestAndReachesEarlierDays() {
        show {
            CatchUpScreen(
                "Channel 1",
                CatchUpUiState(listOf(recording("New", 1), recording("Old", 49)), Operation.Done),
                onPlay = { events += it.title },
                onRetry = {},
            )
        }
        assertFocused("New")
        press(listOf(ok, down, ok))
        assertEquals(listOf("New", "Old"), events)
    }

    @Test
    fun catchUpThatCannotLoadCanBeTriedAgain() {
        show {
            CatchUpScreen(
                "Channel 1",
                CatchUpUiState(loading = Operation.Failed(UiError.Unreachable)),
                onPlay = {},
                onRetry = { events += "retry" },
            )
        }
        assertFocused("Try again")
        press(listOf(ok))
        assertEquals(listOf("retry"), events)
    }

    @Test
    fun liveControlsStayWhileChoosingThenHide() {
        show {
            PlayerScreen(
                PlayerUiState(Station("Channel 1", listOf(channel(1)), channel(1)), channel(1)),
                onNext = {},
                onPrevious = {},
                onLastChannel = { events += "last" },
                onQuality = {},
                onToggleFavorite = { events += "star" },
                channels = flowOf(emptyList()),
                onChoose = {},
                onToggleFavoriteOf = {},
                onCatchUp = { _, _ -> },
                player = null,
                videoOptions = VideoOptions(),
                sleep = Sleep(),
            )
        }
        press(listOf(ok))
        compose.mainClock.advanceTimeBy(6_000)
        assertFocused("Add to favorites")
        press(listOf(ok))
        assertEquals(listOf("star"), events)
        compose.mainClock.advanceTimeBy(9_000)
        compose.waitForIdle()
        // Hidden now, so OK only brings them back.
        press(listOf(ok))
        assertEquals(listOf("star"), events)
    }
}
