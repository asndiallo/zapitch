package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.presentation.settings.SettingsViewModel
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.player.VideoOptions

/** The TV's video settings, which every player follows. */
@Composable
internal fun AppContainer.video(): VideoOptions {
    val viewModel = viewModel(key = "playback") { SettingsViewModel(core.playbackSettings) }
    val settings by viewModel.playback.collectAsStateWithLifecycle()
    return VideoOptions(settings.picture, settings.matchFrameRate, viewModel::nextPicture)
}
