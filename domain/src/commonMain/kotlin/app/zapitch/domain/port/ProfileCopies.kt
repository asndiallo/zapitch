package app.zapitch.domain.port

import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SharedId

/** Every profile with all it chose, at once. */
public interface ProfileCopies {
    public suspend fun read(): List<CopiedProfile>

    /** Erases the profiles there are and puts [profiles] in their place, all or nothing. */
    public suspend fun replaceWith(profiles: List<CopiedProfile>)

    /** What this device's profiles are called on every device. */
    public suspend fun ids(): Map<ProfileId, SharedId>

    /**
     * Puts [profiles] beside the others, all or nothing. One that's already here is replaced, but a PIN it has stays:
     * a backup from before mustn't open what someone has locked since.
     */
    public suspend fun restore(profiles: List<CopiedProfile>)
}
