package app.zapitch.domain.model

/**
 * A viewer, with their own favorites, history and choice of sources.
 *
 * [hasPin] and [kids] are read here but changed only through [app.zapitch.domain.usecase.ChangePin], so a kids
 * profile never exists without a PIN.
 */
public data class Profile(
    val id: ProfileId,
    val name: String,
    val color: ProfileColor,
    val sources: Set<SourceId>,
    val hasPin: Boolean = false,
    val kids: Boolean = false,
) {
    public fun has(source: SourceId): Boolean = source in sources
}

public enum class ProfileColor { Lime, Sky, Coral, Violet, Amber, Teal }
