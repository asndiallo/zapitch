package app.zapitch.domain.model

public data class Category(
    val key: CategoryKey,
    val name: String,
    /** Its country or theme. */
    val group: String = "",
    val section: Section = Section.LiveTv,
)
