package app.zapitch.domain.model

public enum class TitleKind { Movie, Show }

/** Providers number movies and shows separately, so an id is only unique within its source and kind. */
public data class TitleKey(
    val source: SourceId,
    val kind: TitleKind,
    val id: Long,
)

public data class TitleCategoryKey(
    val source: SourceId,
    val kind: TitleKind,
    val id: String,
)

public data class TitleCategory(
    val key: TitleCategoryKey,
    val name: String,
    /** Its language, country or service. */
    val group: String,
)

/** A movie or a show. */
public data class Title(
    val key: TitleKey,
    val name: String,
    val posterUrl: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    /** Such as "4K", or empty when the provider doesn't say. */
    val quality: String = "",
    /** File type of a movie. Shows have one per episode. */
    val extension: String = "",
)

/** A title as a provider describes it, before it belongs to a source. */
public data class CatalogTitle(
    val id: Long,
    val categoryIds: List<String>,
    val name: String,
    val posterUrl: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    val quality: String = "",
    val extension: String = "",
    /** As the provider writes it. Lists of shows usually say; lists of movies don't. */
    val genre: String? = null,
    /** When the provider added it, or for a show last added an episode, if it says. */
    val addedAtMillis: Long? = null,
)

public data class TitleDetails(
    val plot: String? = null,
    val genre: String? = null,
    val cast: String? = null,
    val durationSeconds: Int? = null,
    val seasons: List<Season> = emptyList(),
    /** A wide picture to show behind the page. Providers sometimes give a poster here, which the page then skips. */
    val backdropUrl: String? = null,
    val director: String? = null,
)

public data class Season(
    val number: Int,
    val episodes: List<Episode>,
)

public data class Episode(
    val id: Long,
    val season: Int,
    val number: Int,
    val name: String,
    val extension: String,
    val durationSeconds: Int? = null,
    /** A still from the episode. */
    val imageUrl: String? = null,
    val plot: String? = null,
)
