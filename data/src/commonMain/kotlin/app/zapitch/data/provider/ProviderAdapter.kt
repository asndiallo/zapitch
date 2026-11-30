package app.zapitch.data.provider

import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.StreamFormat
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec

/** One kind of provider. New kinds implement this and are added to [Providers]. */
internal interface ProviderAdapter<A : ProviderAccount> {
    suspend fun authenticate(account: A): A

    suspend fun load(
        account: A,
        onBatch: (List<CatalogChannel>) -> Unit,
    ): List<CatalogCategory>

    suspend fun locate(
        account: A,
        stream: StreamSpec,
        format: StreamFormat,
    ): StreamLocation
}
