package app.zapitch.tv.ui.component

import android.view.Window
import android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/**
 * Keeps the on-screen keyboard app away from the remote's keys. Some TV keyboards go on swallowing the arrow keys
 * after an app closes them, and a window with this flag doesn't talk to the keyboard at all.
 */
fun Window.isolateFromKeyboard() = addFlags(FLAG_ALT_FOCUSABLE_IM)

/** Lets the keyboard reach this window while a field is being edited. */
@Composable
fun AllowKeyboard() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        window.clearFlags(FLAG_ALT_FOCUSABLE_IM)
        onDispose { window.isolateFromKeyboard() }
    }
}
