package app.zapitch.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.tv.material3.MaterialTheme
import app.zapitch.tv.ui.component.StartFocus
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.theme.fadeIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LookTest : RemoteTest() {
    @Test
    fun digitsKeepOneWidthSoClocksStayStill() {
        val (measurer, styles) = styles()
        styles.forEach { style ->
            assertEquals(measurer.width("00:00", style), measurer.width("11:11", style))
        }
    }

    @Test
    fun titlesAreWiderThanText() {
        val (measurer, styles) = styles()
        val (title, text) = styles
        val resized = text.copy(fontSize = title.fontSize, fontWeight = title.fontWeight)
        assertNotEquals(measurer.width("Zapitch", title), measurer.width("Zapitch", resized))
    }

    /** Someone pressing quickly acts on the new screen, which must not wait for its fade. */
    @Test
    fun aScreenTakesKeysWhileItFadesIn() {
        var screen by mutableStateOf("First")
        val pressed = mutableListOf<String>()
        val first = FocusRequester()
        show {
            val name = screen
            key(name) {
                Box(Modifier.fadeIn()) {
                    TvRow(name, onClick = { pressed += name }, Modifier.focusRequester(first))
                }
                StartFocus(first)
            }
        }
        compose.mainClock.autoAdvance = false
        screen = "Second"
        repeat(FRAMES_INTO_FADE) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithText("First").assertDoesNotExist()
        compose.onNodeWithText("Second").assertIsFocused()
        press(listOf(ok))
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(listOf("Second"), pressed)
    }

    private fun styles(): Pair<TextMeasurer, List<TextStyle>> {
        lateinit var measurer: TextMeasurer
        lateinit var styles: List<TextStyle>
        show {
            measurer = rememberTextMeasurer()
            styles = with(MaterialTheme.typography) { listOf(headlineMedium, bodyLarge, titleMedium, labelMedium) }
        }
        return measurer to styles
    }

    private fun TextMeasurer.width(
        text: String,
        style: TextStyle,
    ) = measure(text, style).size.width

    private companion object {
        const val FRAMES_INTO_FADE = 4
    }
}
