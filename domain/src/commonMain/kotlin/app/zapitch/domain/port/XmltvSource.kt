package app.zapitch.domain.port

import app.zapitch.domain.model.CatalogProgramme
import app.zapitch.domain.model.ProviderException
import kotlin.coroutines.cancellation.CancellationException

/** Reads an XMLTV guide from any address, such as one the user added. */
public fun interface XmltvSource {
    /** Delivers programmes in batches, since a guide can be far larger than memory. */
    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun guide(
        address: String,
        onBatch: (List<CatalogProgramme>) -> Unit,
    )
}
