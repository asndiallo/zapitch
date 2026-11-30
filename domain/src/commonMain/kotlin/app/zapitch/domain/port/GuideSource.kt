package app.zapitch.domain.port

import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import kotlin.coroutines.cancellation.CancellationException

/** Reads a provider's guide. */
public fun interface GuideSource {
    /** Delivers programmes in batches, since a guide can be far larger than memory. None when there's no guide. */
    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun guide(
        account: ProviderAccount,
        onBatch: (List<CatalogProgramme>) -> Unit,
    )
}
