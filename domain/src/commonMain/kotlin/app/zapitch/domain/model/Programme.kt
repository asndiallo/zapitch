package app.zapitch.domain.model

/** What a channel shows for a while. */
public data class Programme(
    val title: String,
    val description: String?,
    val startMillis: Long,
    val endMillis: Long,
) {
    public fun isOn(atMillis: Long): Boolean = atMillis in startMillis until endMillis

    /** How much of it is over. */
    public fun fraction(atMillis: Long): Float =
        ((atMillis - startMillis).toFloat() / (endMillis - startMillis)).coerceIn(0f, 1f)
}

/** Guides name channels in their own way, which several channels can share. */
public data class GuideKey(
    val source: SourceId,
    val id: String,
)

/** A programme as a provider describes it, before it belongs to a source. */
public data class CatalogProgramme(
    val guideId: String,
    val programme: Programme,
)

public val Channel.guideKey: GuideKey?
    get() = guideId?.let { GuideKey(key.source, it) }

/** A station's qualities show the same, and not all of them may be in the guide. */
public val Station.guideKey: GuideKey?
    get() = variants.firstNotNullOfOrNull { it.guideKey }
