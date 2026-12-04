package app.zapitch.domain.port

import app.zapitch.domain.model.HashedPin
import app.zapitch.domain.model.PinTries
import app.zapitch.domain.model.ProfileId

/** A profile's PIN, whether it's a kids profile, and the wrong tries. */
public interface PinStore {
    public suspend fun pin(profile: ProfileId): HashedPin?

    /** Both at once, so a kids profile is never left without a PIN. Also forgets the wrong tries. */
    public suspend fun setLock(
        profile: ProfileId,
        pin: HashedPin?,
        kids: Boolean,
    )

    public suspend fun tries(profile: ProfileId): PinTries

    public suspend fun setTries(
        profile: ProfileId,
        tries: PinTries,
    )
}
