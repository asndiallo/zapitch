package app.zapitch.domain.model

/** A viewer, with their own favorites, history and choice of sources. */
public data class Profile(
    val id: ProfileId,
    val name: String,
    val color: ProfileColor,
    val sources: Set<SourceId>,
)

public enum class ProfileColor { Lime, Sky, Coral, Violet, Amber, Teal }
