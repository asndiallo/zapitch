package app.zapitch.tv.ui.ondemand

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import app.zapitch.domain.model.TitleCategory
import app.zapitch.tv.ui.shell.LocalFocusMemory
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

private val FOCUS_WAIT = 1.seconds

/**
 * Movies, or shows: [rows] first, and [everything] over them, which Back leaves. Coming from the menu always starts
 * at the rows; coming back from a title returns to whichever it was opened from.
 */
@Composable
internal fun TitlePlace(
    /** Is given what opens every category, at one of them if there is one. */
    rows: @Composable (open: (TitleCategory?) -> Unit) -> Unit,
    everything: @Composable () -> Unit,
) {
    val memory = LocalFocusMemory.current
    // Kept for coming back from a title, but not for coming from the menu.
    var kept by rememberSaveable { mutableStateOf(false) }
    var showsAll by remember { mutableStateOf(kept && memory.restoring) }
    SideEffect { kept = showsAll }
    var openedFrom by rememberSaveable { mutableStateOf(ALL_CATEGORIES) }
    var switches by remember { mutableIntStateOf(0) }
    var hasFocus by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val parts = rememberSaveableStateHolder()

    fun switch(
        toAll: Boolean,
        focusId: String,
    ) {
        memory.returnTo(focusId)
        showsAll = toAll
        switches++
    }

    // What should have taken focus may be gone, or not have loaded.
    LaunchedEffect(switches) {
        if (switches == 0) return@LaunchedEffect
        delay(FOCUS_WAIT)
        if (!memory.restoring) return@LaunchedEffect
        memory.finishRestoring()
        focus.requestFocus(FocusDirection.Enter)
    }
    // From the menu, Back goes Home as it does everywhere.
    BackHandler(enabled = showsAll && hasFocus) { switch(toAll = false, openedFrom) }

    Box(
        Modifier
            .fillMaxSize()
            .onFocusChanged { hasFocus = it.hasFocus }
            .focusRequester(focus)
            .focusGroup(),
    ) {
        parts.SaveableStateProvider(showsAll) {
            if (showsAll) {
                everything()
            } else {
                rows { category ->
                    openedFrom = memory.lastId ?: ALL_CATEGORIES
                    switch(toAll = true, category?.focusId.orEmpty())
                }
            }
        }
    }
}
