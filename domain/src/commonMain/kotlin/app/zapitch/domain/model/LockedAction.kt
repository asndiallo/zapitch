package app.zapitch.domain.model

/** Something a PIN can stand in the way of. */
public sealed interface LockedAction {
    /** Starting to watch as [profile], from the profile picker or at launch. */
    public data class Enter(
        val profile: Profile,
    ) : LockedAction

    /** Going back to the profile picker from [profile]. */
    public data class Leave(
        val profile: Profile,
    ) : LockedAction

    /** Sources, profiles, countries and updates, from [profile]. */
    public data class OpenSettings(
        val profile: Profile,
    ) : LockedAction

    /** Removing [profile], even while watching as it: whoever picked up the remote didn't have to know its PIN. */
    public data class Remove(
        val profile: Profile,
    ) : LockedAction

    /** Changing or replacing [profile] while watching as [from], or as nobody yet. */
    public data class Edit(
        val profile: Profile,
        val from: ProfileId?,
    ) : LockedAction
}
