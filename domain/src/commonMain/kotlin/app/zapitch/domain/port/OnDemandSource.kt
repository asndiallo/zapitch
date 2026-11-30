package app.zapitch.domain.port

import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKind
import kotlin.coroutines.cancellation.CancellationException

/** Reads movies and shows from a provider. A provider without any has no categories. */
public interface OnDemandSource {
    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun titleCategories(
        account: ProviderAccount,
        kind: TitleKind,
    ): List<CatalogCategory>

    /** One category, or everything when [categoryId] is null, in batches since that can be hundreds of thousands. */
    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun titles(
        account: ProviderAccount,
        kind: TitleKind,
        categoryId: String?,
        onBatch: (List<CatalogTitle>) -> Unit,
    )

    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun details(
        account: ProviderAccount,
        kind: TitleKind,
        id: Long,
    ): TitleDetails

    /** [id] is a movie's or an episode's. */
    @Throws(ProviderException::class, CancellationException::class)
    public suspend fun locate(
        account: ProviderAccount,
        kind: TitleKind,
        id: Long,
        extension: String,
    ): StreamLocation
}
