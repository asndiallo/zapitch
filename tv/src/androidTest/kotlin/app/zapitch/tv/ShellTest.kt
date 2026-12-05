package app.zapitch.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.tv.ui.component.StationList
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.shell.Place
import app.zapitch.tv.ui.shell.ShellScreen
import app.zapitch.tv.ui.shell.rememberFocus
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Moving between places, and coming back. */
@RunWith(AndroidJUnit4::class)
class ShellTest : RemoteTest() {
    private val profile = Profile(ProfileId(1), "Me", ProfileColor.Lime, emptySet())
    private var place by mutableStateOf(Place.Home)
    private var profilePresses = 0

    @Composable
    private fun Shell(
        inFront: Boolean = true,
        content: @Composable (Place) -> Unit,
    ) = ShellScreen(
        place,
        profile,
        inFront,
        onPlace = { place = it },
        onProfile = { profilePresses++ },
        content = content,
    )

    @Composable
    private fun Rows(place: Place) =
        Column {
            (1..3).forEach { TvRow("$place $it", {}, Modifier.rememberFocus("$place/$it")) }
        }

    private fun showRows() = show { Shell { Rows(it) } }

    @Test
    fun opensInTheContent() {
        showRows()
        assertFocused("Home 1")
    }

    @Test
    fun leftOpensTheSidebarAtTheCurrentPlaceAndRightReturns() {
        showRows()
        assertFocused("Home 1")
        press(listOf(down, left))
        assertFocused("Home")
        press(listOf(right))
        assertFocused("Home 2")
    }

    @Test
    fun theMenuIsIconsOnlyUntilItOpens() {
        showRows()
        assertFocused("Home 1")
        // Only the button's description, for accessibility: no name is drawn.
        compose.onNodeWithText("Live TV").assertDoesNotExist()
        press(listOf(left))
        compose.onNodeWithText("Live TV").assertExists()
        press(listOf(right))
        compose.onNodeWithText("Live TV").assertDoesNotExist()
    }

    @Test
    fun okOpensAPlaceAndMovesIntoIt() {
        showRows()
        assertFocused("Home 1")
        press(listOf(left, down, ok))
        assertFocused("LiveTv 1")
        press(listOf(left))
        assertFocused("Live TV")
    }

    @Test
    fun settingsIsLastAndEveryPlaceIsReachable() {
        showRows()
        assertFocused("Home 1")
        press(listOf(left))
        listOf("Live TV", "Guide", "Sports", "Movies", "Shows", "Library", "Settings").forEach {
            press(listOf(down))
            assertFocused(it)
        }
        press(List(Place.entries.size) { up })
        assertFocused("Me")
        press(listOf(ok))
        assertEquals(1, profilePresses)
    }

    @Test
    fun backGoesToTheSidebarThenHome() {
        place = Place.Library
        showRows()
        assertFocused("Library 1")
        pressBack()
        assertFocused("Library")
        pressBack()
        compose.waitForIdle()
        assertEquals(Place.Home, place)
        assertFocused("Home 1")
    }

    @Test
    fun aPlaceThatIsStillLoadingGetsFocusWhenReady() {
        var ready by mutableStateOf(false)
        show { Shell { if (ready) Rows(it) } }
        ready = true
        assertFocused("Home 1")
    }

    @Test
    fun aPlaceWithNothingToFocusLeavesTheSidebarUsable() {
        show { Shell {} }
        assertFocused("Home")
        press(listOf(down))
        assertFocused("Live TV")
    }

    @Test
    fun comingBackFromAnotherScreenLandsOnTheSameRow() {
        var away by mutableStateOf(false)
        show {
            val states = rememberSaveableStateHolder()
            if (away) TvRow("Away", {}) else states.SaveableStateProvider("shell") { Shell { Rows(it) } }
        }
        assertFocused("Home 1")
        press(listOf(down, down))
        assertFocused("Home 3")
        away = true
        compose.waitForIdle()
        away = false
        assertFocused("Home 3")
    }

    @Test
    fun comingBackFromThePlayerLandsOnTheChannelZappedTo() {
        var away by mutableStateOf(false)
        var lastPlayed by mutableStateOf(key(2))
        val stations = stations(40)
        show {
            val states = rememberSaveableStateHolder()
            if (away) {
                TvRow("Away", {})
            } else {
                states.SaveableStateProvider("shell") {
                    Shell { StationList(stations, "list", lastPlayed, {}, {}) }
                }
            }
        }
        assertFocused("Channel 1")
        press(listOf(down))
        away = true
        compose.waitForIdle()
        lastPlayed = key(30)
        away = false
        assertFocused("Channel 30")
    }

    @Test
    fun focusStaysInThePlaceWhenTheFocusedItemDisappears() {
        var rows by mutableStateOf(listOf("Old"))
        show { Shell { Column { rows.forEach { key(it) { TvRow(it, {}, Modifier.rememberFocus(it)) } } } } }
        assertFocused("Old")
        rows = listOf("New 1", "New 2")
        assertFocused("New 1")
        press(listOf(left))
        assertFocused("Home")
    }

    @Test
    fun theShellLeavesFocusToAScreenOnTop() {
        var opened by mutableStateOf(false)
        val focus = FocusRequester()
        show {
            Box {
                Shell(inFront = !opened) { Rows(it) }
                if (opened) {
                    TvRow("On top", {}, Modifier.focusRequester(focus))
                    LaunchedEffect(Unit) { focus.requestFocus() }
                }
            }
        }
        assertFocused("Home 1")
        opened = true
        assertFocused("On top")
        compose.mainClock.advanceTimeBy(3_000)
        compose.waitForIdle()
        assertFocused("On top")
    }
}
