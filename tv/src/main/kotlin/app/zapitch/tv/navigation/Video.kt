package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.presentation.settings.SettingsViewModel
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.player.VideoOptions
import app.zapitch.tv.player.tvPictures

/** The TV's playback settings, changed in Settings and in the players. */
@Composable
internal fun AppContainer.playbackSettings(): SettingsViewModel =
    viewModel(key = "playback") { SettingsViewModel(core.playbackSettings, tvPictures) }

/** The TV's video settings, which every player follows. */
@Composable
internal fun AppContainer.video(): VideoOptions {
    val viewModel = playbackSettings()
    val settings by viewModel.playback.collectAsStateWithLifecycle()
    return VideoOptions(settings.picture, settings.matchFrameRate, viewModel::nextPicture)
}
