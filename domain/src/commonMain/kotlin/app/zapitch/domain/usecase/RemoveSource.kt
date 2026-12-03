package app.zapitch.domain.usecase

import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.SourceStore

public class RemoveSource(
    private val sources: SourceStore,
    private val vault: AccountVault,
    private val guides: GuideAddresses,
) {
    public suspend operator fun invoke(source: SourceId) {
        // The login and guide addresses first, so they can't outlive their source.
        vault.remove(source)
        guides.remove(source)
        sources.remove(source)
    }
}
