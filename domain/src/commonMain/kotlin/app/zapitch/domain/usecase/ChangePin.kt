package app.zapitch.domain.usecase

import app.zapitch.domain.model.HashedPin
import app.zapitch.domain.model.PinChange
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.port.PinHasher
import app.zapitch.domain.port.PinStore

public class ChangePin(
    private val store: PinStore,
    private val hasher: PinHasher,
) {
    /** A kids profile must end up with a PIN, or nothing keeps a child in it. */
    public suspend operator fun invoke(
        profile: ProfileId,
        change: PinChange,
        kids: Boolean,
    ) {
        val pin =
            when (change) {
                PinChange.Keep -> store.pin(profile)
                PinChange.Remove -> null
                is PinChange.Set -> hashed(change.digits)
            }
        require(!kids || pin != null) { "A kids profile needs a PIN" }
        store.setLock(profile, pin, kids)
    }

    private fun hashed(digits: String): HashedPin {
        require(PinRules.isValid(digits)) { "A PIN is ${PinRules.LENGTH} digits" }
        val salt = hasher.newSalt()
        return HashedPin(hasher.hash(digits, salt), salt)
    }
}
