package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.player.VideoOptions

/** The TV's video settings, which every player follows. */
@Composable
internal fun AppContainer.video(): VideoOptions {
    val settings by core.playbackSettings.settings.collectAsStateWithLifecycle()
    return VideoOptions(settings.picture, settings.matchFrameRate)
}
