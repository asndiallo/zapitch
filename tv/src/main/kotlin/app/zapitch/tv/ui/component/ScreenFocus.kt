package app.zapitch.tv.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import app.zapitch.tv.ui.shell.FocusMemory
import app.zapitch.tv.ui.shell.LocalFocusMemory
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

private val RESTORE_WAIT = 1.seconds

/**
 * For a screen on top of the sidebar: focus starts at [first], and returns to where the user was when coming back. The
 * screen says when [ready] there's something to focus.
 */
@Composable
internal fun ScreenFocus(
    ready: Boolean = true,
    content: @Composable (first: FocusRequester) -> Unit,
) {
    val memory = rememberSaveable(saver = FocusMemory.Saver) { FocusMemory() }
    val first = remember { FocusRequester() }
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        // Coming back, the remembered item takes focus, unless it's gone. Not decided by where focus is, because the
        // system may already have put it somewhere.
        if (memory.restoring) {
            delay(RESTORE_WAIT)
            if (!memory.restoring) return@LaunchedEffect
            memory.finishRestoring()
        }
        first.requestFocus()
    }
    CompositionLocalProvider(LocalFocusMemory provides memory) { content(first) }
}
