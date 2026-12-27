package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zapitch.domain.model.Profile
import app.zapitch.domain.playback.PlaybackStatus
import app.zapitch.presentation.player.PlayerUiState
import app.zapitch.tv.player.LivePlayer
import app.zapitch.tv.player.PlayStream

/** Plays the live channel in view, full screen or beside the lists. It draws nothing: the screens show its picture. */
@Composable
internal fun LivePlayback(
    visits: LiveVisits,
    profile: Profile,
    onGone: (Route.Player) -> Unit,
) {
    val route = visits.current
    LaunchedEffect(route) { visits.endOthers() }
    DisposableEffect(visits) { onDispose { visits.endAll() } }
    LifecycleStartEffect(visits) {
        // Someone who left the app and comes back to its lists didn't ask for a stream.
        onStopOrDispose { visits.stopCorner() }
    }
    if (route == null) return
    val visit = visits.of(route)
    key(visit) {
        val viewModel = visit.viewModel
        val state by viewModel.state.collectAsStateWithLifecycle()
        if (visits.plays(route)) HoldPlayer(visit, state)
        val player = visit.player
        PlayStream(
            player,
            state.stream,
            viewModel::reload,
            stop = { stop() },
            open = { open(it.location, state.station?.name.orEmpty()) },
        )
        player?.let {
            val status by it.status.collectAsStateWithLifecycle()
            LaunchedEffect(status) {
                (status as? PlaybackStatus.Failed)?.let { failed -> viewModel.onFailed(failed.failure) }
            }
        }
        val gone = state.channel?.let { !profile.has(it.key.source) } == true
        LaunchedEffect(gone) { if (gone) onGone(route) }
    }
}

/** The player exists only while the app is visible, which frees the provider connection on exit. */
@Composable
private fun HoldPlayer(
    visit: LiveVisit,
    state: PlayerUiState,
) {
    val context = LocalContext.current
    val reload by rememberUpdatedState(visit.viewModel::reload)
    LifecycleStartEffect(visit, state.buffering, state.livePause) {
        val created = LivePlayer(context, state.buffering, state.livePause, requestStream = { reload() })
        visit.player = created
        onStopOrDispose {
            visit.player = null
            created.release()
        }
    }
}
