package app.zapitch.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategory
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.ondemand.TitleBrowserUiState
import app.zapitch.presentation.ondemand.TitleRow
import app.zapitch.presentation.ondemand.TitleRowsUiState
import app.zapitch.tv.ui.ondemand.TitleBrowser
import app.zapitch.tv.ui.ondemand.TitlePlace
import app.zapitch.tv.ui.ondemand.TitleRows
import app.zapitch.tv.ui.ondemand.TitleRowsActions
import app.zapitch.tv.ui.shell.Place
import app.zapitch.tv.ui.shell.ShellScreen
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TitleRowsScreenTest : RemoteTest() {
    private val events = mutableListOf<String>()
    private val profile = Profile(ProfileId(1), "Me", ProfileColor.Lime, emptySet())
    private val categories =
        (1..12).map { TitleCategory(TitleCategoryKey(SourceId(1), TitleKind.Movie, "$it"), "Category $it", "EN") }
    private val ready =
        TitleRowsUiState(
            groups = listOf("EN", "FR"),
            group = "EN",
            newest = films("New", 3),
            rows = categories.take(8).map { TitleRow(it, films(it.name, 4), hasMore = true) },
            loading = Operation.Done,
        )
    private var rows by mutableStateOf(ready)
    private var place by mutableStateOf(Place.Movies)
    private var opened by mutableStateOf(categories.first())

    private fun films(
        name: String,
        count: Int,
    ) = (1L..count).map { Title(TitleKey(SourceId(1), TitleKind.Movie, it), "$name film $it", year = 2020) }

    private fun showMovies() =
        show {
            ShellScreen(place, profile, inFront = true, { place = it }, {}) {
                if (it != Place.Movies) return@ShellScreen
                TitlePlace(
                    rows = { open ->
                        TitleRows(
                            TitleKind.Movie,
                            rows,
                            look = null,
                            TitleRowsActions(
                                onGroup = { events += it },
                                onOpen = { events += it.name },
                                onSearch = { events += "search" },
                                onCategories = {
                                    opened = it ?: categories.first()
                                    open(it)
                                },
                                onReach = { events += "row $it" },
                                onLook = {},
                            ),
                        )
                    },
                    everything = {
                        TitleBrowser(
                            "Every movie",
                            TitleBrowserUiState(
                                listOf("EN"),
                                "EN",
                                categories,
                                opened.key,
                                films("Listed", 10),
                                Operation.Done,
                            ),
                            onGroup = {},
                            onCategory = {},
                            onOpen = { events += it.name },
                            onSearch = {},
                        )
                    },
                )
            }
        }

    @Test
    fun moviesStartAtTheNewestFilmAndTheRowInFocusIsAtTheTop() {
        showMovies()
        assertFocused("New film 1")
        press(listOf(right, ok, down))
        assertFocused("Category 1 film 2")
        press(listOf(down))
        assertFocused("Category 2 film 2")
        compose.onNodeWithText("Category 2").assertIsDisplayed()
        compose.onNodeWithText("Recently added").assertIsNotDisplayed()
        assertEquals(listOf("New film 2", "row 0", "row 1"), events)
        press(listOf(up, up))
        assertFocused("New film 2")
    }

    @Test
    fun oneUpFromTheFirstRowReachesTheButtonsAndDownComesBack() {
        showMovies()
        press(listOf(right, right, up))
        assertFocused("EN")
        press(listOf(right, ok, right, ok, right))
        assertFocused("All categories")
        assertEquals(listOf("FR", "search"), events)
        press(listOf(down))
        assertFocused("New film 3")
    }

    @Test
    fun aRowEndsInItsWholeCategoryAndBackReturnsToIt() {
        showMovies()
        press(List(8) { down } + List(4) { right })
        assertFocused("See all")
        press(listOf(ok))
        compose.onNodeWithText("Every movie").assertIsDisplayed()
        assertFocused("Category 8")
        pressBack()
        assertFocused("See all")
        compose.onNodeWithText("Category 8").assertExists()
    }

    @Test
    fun everyCategoryIsAButtonAwayAndTheMenuStartsAtTheRowsAgain() {
        showMovies()
        press(listOf(up, right, right, right, ok))
        assertFocused("Category 1")
        pressBack()
        assertFocused("All categories")
        press(listOf(ok))
        assertFocused("Category 1")
        compose.runOnUiThread { place = Place.Library }
        compose.waitForIdle()
        compose.runOnUiThread { place = Place.Movies }
        assertFocused("New film 1")
        compose.onNodeWithText("Every movie").assertDoesNotExist()
    }

    @Test
    fun rowsThatComeLateTakeFocusUnlessSomeoneMoved() {
        rows = TitleRowsUiState(listOf("EN", "FR"), "EN")
        showMovies()
        assertFocused("EN")
        rows = ready
        assertFocused("New film 1")
        press(listOf(up, right, ok))
        assertEquals("FR", events.last())
        rows = TitleRowsUiState(listOf("EN", "FR"), "FR")
        assertFocused("FR")
        rows = ready.copy(group = "FR")
        compose.waitForIdle()
        assertFocused("FR")
    }
}
