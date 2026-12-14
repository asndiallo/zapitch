package app.zapitch.tv.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager

/**
 * Focus starts at [first], and shows. When a press replaces one screen with another, Android gives focus to something
 * on the new one before that can listen for it, so it has focus and doesn't look it. Focusing it again does nothing,
 * unless focus was taken away first.
 */
@Composable
internal fun StartFocus(first: FocusRequester) {
    val focus = LocalFocusManager.current
    LaunchedEffect(first) {
        focus.clearFocus()
        first.requestFocus()
    }
}
