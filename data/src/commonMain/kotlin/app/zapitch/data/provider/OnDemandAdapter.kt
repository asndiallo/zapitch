package app.zapitch.data.provider

import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKind

/** Movies and shows of one kind of provider. */
internal interface OnDemandAdapter<A : ProviderAccount> {
    suspend fun categories(
        account: A,
        kind: TitleKind,
    ): List<CatalogCategory>

    suspend fun titles(
        account: A,
        kind: TitleKind,
        categoryId: String?,
        onBatch: (List<CatalogTitle>) -> Unit,
    )

    suspend fun details(
        account: A,
        kind: TitleKind,
        id: Long,
    ): TitleDetails

    fun locate(
        account: A,
        kind: TitleKind,
        id: Long,
        extension: String,
    ): StreamLocation
}
