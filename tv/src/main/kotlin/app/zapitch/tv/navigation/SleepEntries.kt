package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.player.Sleep
import app.zapitch.tv.player.SleepWarning

/** The sleep timer, which every player shows. */
@Composable
internal fun AppContainer.sleep(): Sleep {
    val state by core.sleepTimer.state.collectAsStateWithLifecycle()
    return Sleep(state, core.sleepTimer::next)
}

/**
 * Over whatever plays: a minute's warning, then the player closes, which also frees the provider connection. The TV's
 * own sleep takes over from there.
 */
@Composable
internal fun SleepTimerEnd(
    container: AppContainer,
    onStop: () -> Unit,
) {
    val state by container.core.sleepTimer.state
        .collectAsStateWithLifecycle()
    LaunchedEffect(container) {
        container.core.sleepTimer.expired
            .collect { onStop() }
    }
    if (state.warning) SleepWarning(onKeepWatching = container.core.sleepTimer::cancel)
}

/** Closes the player on top, if there's one. */
internal fun MutableList<Route>.stopPlaying() {
    val top = lastOrNull()
    if (top is Route.Player || top is Route.Watch || top is Route.Recording) removeAt(lastIndex)
}
