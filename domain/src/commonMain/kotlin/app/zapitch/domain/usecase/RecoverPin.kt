package app.zapitch.domain.usecase

import app.zapitch.domain.model.PinTries
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.PinStore

/**
 * A forgotten PIN gives way to the provider password of one of the profile's sources: whoever pays for the service
 * knows it. A playlist link or a portal has no password, so a profile with only those can't be recovered this way.
 */
public class RecoverPin(
    private val vault: AccountVault,
    private val store: PinStore,
) {
    public suspend fun isPossible(profile: Profile): Boolean = passwords(profile).isNotEmpty()

    /**
     * True, and the wrong tries forgotten, when [password] is one of the profile's. It works during a wait, so a child
     * guessing PINs can't lock a parent out; typing a password is too slow to guess with.
     */
    public suspend operator fun invoke(
        profile: Profile,
        password: String,
    ): Boolean {
        val typed = password.encodeToByteArray()
        val matches = passwords(profile).any { CheckPin.sameBytes(it.encodeToByteArray(), typed) }
        if (matches) store.setTries(profile.id, PinTries())
        return matches
    }

    private suspend fun passwords(profile: Profile): List<String> =
        profile.sources.mapNotNull { (vault.load(it) as? ProviderAccount.Xtream)?.password?.takeIf(String::isNotEmpty) }
}
