package app.zapitch.tv

import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isFocused
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.zapitch.presentation.backup.RestoreState
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.pairing.PairingState
import app.zapitch.presentation.sync.PairState
import app.zapitch.tv.ui.backup.RestoreScreen
import app.zapitch.tv.ui.signin.SignInScreen
import app.zapitch.tv.ui.sync.PairScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A screen that takes the place of another must show where its focus starts, not only have it. */
@RunWith(AndroidJUnit4::class)
class FirstFocusTest : RemoteTest() {
    private enum class Screen { SignIn, Pair, Restore }

    private var screen by mutableStateOf(Screen.SignIn)

    @Test
    fun pairingShowsItsFocus() = opens(Screen.Pair)

    @Test
    fun restoringShowsItsFocus() = opens(Screen.Restore)

    @Test
    fun onceANewTvIsPairedThereIsOnlyAWayOn() {
        var state by mutableStateOf<PairState>(PairState.Finishing)
        val events = mutableListOf<String>()
        show { PairScreen(state, { events += "start" }, { events += "confirm" }, { events += "leave" }) }
        assertFocused("Stop")
        state = PairState.Paired("Office")
        assertFocused("Done")
        press(listOf(ok))
        assertEquals(listOf("leave"), events)
    }

    private fun opens(next: Screen) {
        show {
            when (screen) {
                Screen.SignIn -> {
                    SignInScreen(
                        Operation.Idle,
                        PairingState.Off,
                        { _, _ -> },
                        {},
                        onRestore = { screen = Screen.Restore },
                        onPair = { screen = Screen.Pair },
                    )
                }

                Screen.Pair -> {
                    PairScreen(PairState.Waiting("10.0.0.2:4000"), {}, {}, {})
                }

                Screen.Restore -> {
                    RestoreScreen(PairingState.Off, RestoreState.Idle, {}, { _, _ -> }, {}, {}, {})
                }
            }
        }
        val keys = listOf(down, down, down, down, right) + if (next == Screen.Restore) listOf(right) else emptyList()
        press(keys)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.waitUntil { screen == next }
        compose.waitForIdle()
        // Focused buttons and rows are light, and the others as dark as the screen.
        val pixels = compose.onNode(isFocused()).captureToImage().toPixelMap()
        assertTrue(pixels[pixels.width / 2, pixels.height - pixels.height / 8].luminance() > 0.5f)
    }
}
