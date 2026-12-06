package app.zapitch.tv

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.StreamSpec
import app.zapitch.presentation.common.StationItem
import app.zapitch.tv.ui.theme.ZapitchTheme
import org.junit.Rule

/** Drives screens the way someone with a remote does. */
@OptIn(ExperimentalTestApi::class)
abstract class RemoteTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    protected val up = Key.DirectionUp
    protected val down = Key.DirectionDown
    protected val left = Key.DirectionLeft
    protected val right = Key.DirectionRight
    protected val ok = Key.DirectionCenter

    protected fun show(content: @Composable () -> Unit) {
        compose.setContent { ZapitchTheme(content) }
        compose.waitForIdle()
    }

    protected fun press(keys: List<Key>) =
        keys.forEach { key ->
            // The last root is a card over the screen, when there is one: it has the keys.
            compose.onAllNodes(isRoot()).onLast().performKeyInput { pressKey(key) }
            compose.waitForIdle()
        }

    protected fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /**
     * Back through the window manager, as a remote sends it. A card or pad over the screen is a window of its own, and
     * only closes on a key that reaches that window: [press] hands keys straight to Compose.
     */
    protected fun pressBackInWindow() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    protected fun assertFocused(text: String) {
        val named: SemanticsMatcher = hasText(text) or hasAnyDescendant(hasText(text)) or hasContentDescription(text)
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodes(isFocused() and named).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(isFocused() and named).assertIsFocused()
    }

    /** Waits for what's shown only after a moment, such as placeholders. */
    protected fun awaitDescribed(text: String) {
        compose.waitUntil(
            WAIT_MILLIS,
        ) { compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }
    }

    protected fun key(id: Long) = ChannelKey(SourceId(1), id)

    protected fun channel(id: Long) = Channel(key(id), "Channel $id", null, null, 0, StreamSpec(""))

    protected fun stations(count: Int): List<StationItem> =
        (1L..count).map { StationItem(Station("Channel $it", listOf(channel(it)), channel(it)), favorite = false) }

    private companion object {
        const val WAIT_MILLIS = 4_000L
    }
}
