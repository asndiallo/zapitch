package app.zapitch.domain.port

import app.zapitch.domain.model.PlaybackSettings
import kotlinx.coroutines.flow.StateFlow

public interface PlaybackSettingsStore {
    public val settings: StateFlow<PlaybackSettings>

    public fun update(settings: PlaybackSettings)
}
