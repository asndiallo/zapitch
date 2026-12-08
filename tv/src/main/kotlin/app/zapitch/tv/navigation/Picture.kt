package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zapitch.domain.model.PictureFit
import app.zapitch.tv.di.AppContainer

/** The TV's picture setting, which every player follows. */
@Composable
internal fun AppContainer.picture(): PictureFit {
    val settings by core.playbackSettings.settings.collectAsStateWithLifecycle()
    return settings.picture
}
