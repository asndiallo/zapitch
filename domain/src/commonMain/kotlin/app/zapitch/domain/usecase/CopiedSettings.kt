package app.zapitch.domain.usecase

import app.zapitch.domain.model.CopiedPreferences
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.port.PlaybackSettingsStore

/** The settings that are for every device of a person. */
public fun PlaybackSettings.taste(): CopiedPreferences = CopiedPreferences(groupQualities, autoplayNext)

/** Takes over someone's taste, and leaves what suits this device's screen, storage or network. */
internal fun PlaybackSettingsStore.use(preferences: CopiedPreferences) {
    update(
        settings.value.copy(groupQualities = preferences.groupQualities, autoplayNext = preferences.autoplayNext),
    )
}
