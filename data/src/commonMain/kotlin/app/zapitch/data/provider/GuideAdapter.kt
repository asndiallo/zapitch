package app.zapitch.data.provider

import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.ProviderAccount

/** The guide of one kind of provider. */
internal fun interface GuideAdapter<A : ProviderAccount> {
    suspend fun load(
        account: A,
        onBatch: (List<CatalogProgramme>) -> Unit,
    )
}
