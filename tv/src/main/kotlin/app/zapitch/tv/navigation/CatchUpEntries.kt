package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.presentation.catchup.CatchUpViewModel
import app.zapitch.presentation.catchup.RecordingViewModel
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.player.ondemand.WatchScreen
import app.zapitch.tv.ui.catchup.CatchUpScreen

@Composable
internal fun CatchUpEntry(
    route: Route.CatchUp,
    container: AppContainer,
    onGo: (Route) -> Unit,
) {
    val viewModel = viewModel { CatchUpViewModel(route.channel, container.core.catchUp) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    CatchUpScreen(
        channel = route.name,
        state = state,
        onPlay = { onGo(Route.Recording(route.channel, it)) },
        onRetry = viewModel::load,
    )
}

@Composable
internal fun RecordingEntry(
    route: Route.Recording,
    container: AppContainer,
    onExit: () -> Unit,
) {
    val viewModel = viewModel { RecordingViewModel(route.channel, route.programme, container.core.catchUp) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    WatchScreen(
        state = state,
        onProgress = { position, _ -> viewModel.onProgress(position) },
        onEnded = viewModel::onEnded,
        onNext = {},
        onReload = viewModel::reload,
        onExit = onExit,
        videoOptions = container.video(),
        sleep = container.sleep(),
    )
}
