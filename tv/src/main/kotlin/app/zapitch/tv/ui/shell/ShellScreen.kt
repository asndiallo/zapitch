package app.zapitch.tv.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import app.zapitch.domain.model.Profile
import app.zapitch.tv.ui.theme.fadeIn
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private const val FOCUS_TRIES = 40
private const val RESTORE_TRIES = 20
private val FOCUS_RETRY = 50.milliseconds

internal val placeStart = 12.dp
private val placeTop = 27.dp
private val placeEnd = 48.dp

/** Lets a picture behind a place reach the screen's edges, the left one [margin] away. */
internal fun Modifier.overPlaceMargins(margin: Dp = placeStart): Modifier =
    layout { measurable, constraints ->
        val start = margin.roundToPx()
        val top = placeTop.roundToPx()
        val size =
            Constraints.fixed(constraints.maxWidth + start + placeEnd.roundToPx(), constraints.maxHeight + top)
        val picture = measurable.measure(size)
        layout(constraints.maxWidth, constraints.maxHeight) { picture.place(-start, -top) }
    }

/** The sidebar of places, and the place being visited. */
@Composable
fun ShellScreen(
    place: Place,
    profile: Profile,
    /** False once another screen is on top, even while this one is still leaving. */
    inFront: Boolean,
    onPlace: (Place) -> Unit,
    onProfile: () -> Unit,
    content: @Composable (Place) -> Unit,
) {
    val memory = rememberSaveable(saver = FocusMemory.Saver) { FocusMemory() }
    SideEffect { memory.inFront = inFront }
    val contentFocus = remember { FocusRequester() }
    val sidebarFocus = remember { FocusRequester() }
    var inSidebar by remember { mutableStateOf(false) }
    val states = rememberSaveableStateHolder()
    var hasFocus by remember { mutableStateOf(false) }
    var goingToSidebar by remember { mutableStateOf(false) }
    val goToSidebar = {
        goingToSidebar = true
        sidebarFocus.requestFocus()
        goingToSidebar = false
    }

    // A place may still be loading, so there can be nothing to focus yet.
    LaunchedEffect(place) {
        if (memory.restoring && waitUntil(RESTORE_TRIES) { !memory.restoring }) return@LaunchedEffect
        memory.finishRestoring()
        val focused = waitUntil(FOCUS_TRIES) { contentFocus.requestFocus(FocusDirection.Enter) }
        if (!focused) goToSidebar()
    }

    // Focus vanishes along with a focused item that disappears.
    // It also leaves for a screen on top, which must keep it.
    LaunchedEffect(hasFocus, inFront) {
        if (hasFocus || !inFront || memory.restoring) return@LaunchedEffect
        waitUntil(FOCUS_TRIES) { contentFocus.requestFocus(FocusDirection.Enter) }
    }

    // Back goes to the sidebar, then Home, then out.
    BackHandler(enabled = !(inSidebar && place == Place.Home)) {
        if (inSidebar) onPlace(Place.Home) else goToSidebar()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onFocusChanged { hasFocus = it.hasFocus },
    ) {
        CompositionLocalProvider(LocalFocusMemory provides memory) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(start = sidebarWidth)
                    .focusRequester(contentFocus)
                    .focusRestorer()
                    .focusGroup()
                    .padding(start = placeStart, top = placeTop, end = placeEnd),
            ) {
                states.SaveableStateProvider(place) { Box(Modifier.fadeIn()) { content(place) } }
            }
        }
        MenuShade(inSidebar)
        Sidebar(
            place = place,
            profile = profile,
            expanded = inSidebar,
            currentFocus = sidebarFocus,
            returnFocus = { !goingToSidebar && contentFocus.requestFocus(FocusDirection.Enter) },
            onFocus = { inSidebar = it },
            onPlace = onPlace,
            onProfile = onProfile,
        )
    }
}

/** Darkens the screen behind the open menu, most where its names are, so they read over any picture. */
@Composable
private fun MenuShade(open: Boolean) {
    val shown by animateFloatAsState(if (open) 1f else 0f, label = "shade")
    if (shown == 0f) return
    val background = MaterialTheme.colorScheme.background
    Box(
        Modifier.fillMaxSize().alpha(shown).background(
            Brush.horizontalGradient(
                0f to background.copy(alpha = 0.98f),
                NAMES_END to background.copy(alpha = 0.9f),
                FADE_END to background.copy(alpha = 0.35f),
                1f to background.copy(alpha = 0.1f),
            ),
        ),
    )
}

private const val NAMES_END = 0.23f
private const val FADE_END = 0.48f

private suspend fun waitUntil(
    tries: Int,
    condition: () -> Boolean,
): Boolean {
    repeat(tries) {
        if (condition()) return true
        delay(FOCUS_RETRY)
    }
    return condition()
}
