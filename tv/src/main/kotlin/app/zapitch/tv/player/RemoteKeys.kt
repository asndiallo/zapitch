package app.zapitch.tv.player

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onKeyEvent

private val okKeys = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)

/**
 * OK, once it's let go. Buttons act on letting go too, so if this acted on the press and moved focus to a button, that
 * button would be pressed by the same OK.
 */
@Composable
internal fun Modifier.onOk(onOk: () -> Unit): Modifier {
    var down by remember { mutableStateOf(false) }
    return onKeyEvent { event ->
        val key = event.nativeKeyEvent
        if (key.keyCode !in okKeys) return@onKeyEvent false
        if (key.action == KeyEvent.ACTION_DOWN) {
            down = true
        } else if (down) {
            down = false
            onOk()
        }
        true
    }
}
