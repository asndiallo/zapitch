package app.zapitch.tv.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.presentation.sync.PairState
import app.zapitch.presentation.sync.PairViewModel
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.ui.sync.PairScreen

/** Until the other device's profiles are here, which ends the first run by itself. */
@Composable
internal fun PairEntry(
    container: AppContainer,
    onLeave: () -> Unit,
) {
    val viewModel = viewModel(key = "pair") { PairViewModel(container.pairHost) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(Unit) {
        if (viewModel.state.value !is PairState.Paired) viewModel.start()
        onStopOrDispose { if (viewModel.state.value !is PairState.Paired) viewModel.stop() }
    }
    val leave = {
        viewModel.stop()
        onLeave()
    }
    BackHandler(onBack = leave)
    PairScreen(state, onStart = viewModel::start, onConfirm = viewModel::confirm, onLeave = leave)
}
