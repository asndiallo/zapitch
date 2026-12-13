package app.zapitch.domain.usecase

import app.zapitch.domain.model.CopiedPreferences
import app.zapitch.domain.port.PlaybackSettingsStore

/** Takes over someone's taste, and leaves what suits this device's screen, storage or network. */
internal fun PlaybackSettingsStore.use(preferences: CopiedPreferences) {
    update(
        settings.value.copy(groupQualities = preferences.groupQualities, autoplayNext = preferences.autoplayNext),
    )
}
