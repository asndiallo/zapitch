package app.zapitch.tv.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/** Remembers which item had focus, so coming back from another screen lands on it. */
@Stable
class FocusMemory(
    lastId: String? = null,
) {
    var lastId: String? by mutableStateOf(lastId)
        private set

    /** True until the remembered item has taken focus again. */
    var restoring: Boolean by mutableStateOf(lastId != null)
        private set

    /** False while another screen covers this one: focus can still move here as it leaves, but not by the user. */
    var inFront: Boolean = true

    fun focused(id: String) {
        if (!restoring && inFront) lastId = id
    }

    /** Sends the return elsewhere, for example to the channel someone zapped to. */
    fun redirect(id: String) {
        if (restoring) lastId = id
    }

    /** The part of the screen that comes next has [id], and it should take focus. */
    fun returnTo(id: String) {
        lastId = id
        restoring = true
    }

    fun finishRestoring() {
        restoring = false
    }

    companion object {
        val Saver: Saver<FocusMemory, String> = Saver(save = { it.lastId }, restore = { FocusMemory(it) })
    }
}

val LocalFocusMemory = compositionLocalOf { FocusMemory() }

/** [id] must be unique on the screen. */
@Composable
fun Modifier.rememberFocus(id: String): Modifier {
    val memory = LocalFocusMemory.current
    val requester = remember { FocusRequester() }
    if (memory.restoring && memory.lastId == id) {
        LaunchedEffect(id) {
            requester.requestFocus()
            memory.finishRestoring()
        }
    }
    return focusRequester(requester).onFocusChanged { if (it.isFocused) memory.focused(id) }
}
