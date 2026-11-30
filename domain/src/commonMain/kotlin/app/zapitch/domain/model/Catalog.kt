package app.zapitch.domain.model

/** A category as a provider describes it, before it belongs to a source. */
public data class CatalogCategory(
    val id: String,
    val name: String,
    val group: String,
)

/** A channel as a provider describes it, before it belongs to a source. */
public data class CatalogChannel(
    val id: Long,
    val categoryIds: List<String>,
    val name: String,
    val logoUrl: String? = null,
    val guideId: String? = null,
    val archiveDays: Int = 0,
    val stream: StreamSpec,
    val variant: Variant? = null,
    val event: SportsEvent? = null,
)
