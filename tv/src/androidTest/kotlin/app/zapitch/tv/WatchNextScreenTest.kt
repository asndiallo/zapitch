package app.zapitch.tv

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.tv.ui.ondemand.WatchNextScreen
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchNextScreenTest : RemoteTest() {
    private val events = mutableListOf<String>()
    private val titles = (1L..9).map { Title(TitleKey(SourceId(1), TitleKind.Movie, it), "Film $it", year = 2020) }

    private fun showNext() =
        show {
            WatchNextScreen(
                titles,
                look = null,
                onLook = { events += "look ${it?.id}" },
                onOpen = { events += it.name },
                onClose = { events += "close" },
            )
        }

    @Test
    fun theFirstSuggestionHasFocusAndNothingOpensByItself() {
        showNext()
        compose.onNodeWithText("Watch next").assertIsDisplayed()
        assertFocused("Film 1")
        assertEquals(listOf("look 1"), events)
        press(listOf(right, ok))
        assertEquals(listOf("look 1", "look 2", "Film 2"), events)
    }

    @Test
    fun closeIsOnePressUp() {
        showNext()
        assertFocused("Film 1")
        press(listOf(up))
        assertFocused("Close")
        press(listOf(down))
        assertFocused("Film 1")
        press(listOf(up, ok))
        assertEquals("close", events.last())
    }
}
