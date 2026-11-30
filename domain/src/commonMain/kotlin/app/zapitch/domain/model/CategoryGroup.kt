package app.zapitch.domain.model

/** A country or theme. While a source has no selected group, all of its groups are shown. */
public data class CategoryGroup(
    val source: SourceId,
    val name: String,
    val categoryCount: Int,
    val selected: Boolean,
)
