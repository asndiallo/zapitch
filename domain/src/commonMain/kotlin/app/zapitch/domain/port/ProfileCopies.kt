package app.zapitch.domain.port

import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SharedNames

/** Every profile with all it chose, at once. */
public interface ProfileCopies {
    public suspend fun read(): List<CopiedProfile>

    /** What this device's profiles are called on every device, and were in older backups. */
    public suspend fun names(): Map<ProfileId, SharedNames>

    /**
     * Puts [profiles] beside the others, all or nothing. One that's already here is replaced, but a PIN it has stays:
     * a backup from before mustn't open what someone has locked since. Two that are one here now are two again.
     */
    public suspend fun restore(profiles: List<CopiedProfile>)
}
