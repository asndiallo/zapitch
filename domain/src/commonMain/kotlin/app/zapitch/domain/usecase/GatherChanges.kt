package app.zapitch.domain.usecase

import app.zapitch.domain.model.DeviceChanges
import app.zapitch.domain.model.Heard
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.SyncStore

/** What changed here, for the device that asks. */
public class GatherChanges(
    private val store: SyncStore,
    private val vault: AccountVault,
    private val guides: GuideAddresses,
    private val settings: PlaybackSettingsStore,
) {
    /** What's kept outside the database is read after it, so it's never older than its note says. */
    public suspend operator fun invoke(heard: Heard): DeviceChanges {
        val changes = store.changes(heard)
        return changes.copy(
            sources = changes.sources.map { it.copy(account = vault.load(it.id), guides = guides.of(it.id)) },
            preferences = settings.settings.value.taste(),
        )
    }
}
