package app.zapitch.domain.usecase

import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.SourceStore

public class RemoveSource(
    private val sources: SourceStore,
    private val vault: AccountVault,
) {
    public suspend operator fun invoke(source: SourceId) {
        // The login first, so it can't outlive its source.
        vault.remove(source)
        sources.remove(source)
    }
}
