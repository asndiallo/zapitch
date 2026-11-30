package app.zapitch.domain.usecase

import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.CatalogSource
import app.zapitch.domain.port.ProfileStore
import app.zapitch.domain.port.SourceStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Signs in to a provider and gives its channels to a profile, creating the first profile if there is none. */
public class AddSource(
    private val provider: CatalogSource,
    private val sources: SourceStore,
    private val profiles: ProfileStore,
    private val vault: AccountVault,
    private val refresh: RefreshSource,
) {
    public suspend operator fun invoke(
        account: ProviderAccount,
        name: String,
        profile: ProfileId?,
        firstProfileName: String,
    ) {
        val verified = provider.authenticate(account)
        val source = existing(verified)?.also { refresh(it, verified) } ?: create(name, verified)
        attach(source, profile, firstProfileName)
    }

    /** Signing in twice with the same details must not download and store everything twice. */
    private suspend fun existing(account: ProviderAccount): SourceId? =
        sources
            .sources()
            .first()
            .map { it.id }
            .firstOrNull { vault.load(it) == account }

    private suspend fun create(
        name: String,
        account: ProviderAccount,
    ): SourceId {
        val source = sources.create(name)
        var complete = false
        try {
            refresh(source, account)
            vault.save(source, account)
            complete = true
        } finally {
            // Leaves nothing behind after a failure or when the user goes back.
            if (!complete) withContext(NonCancellable) { sources.remove(source) }
        }
        return source
    }

    private suspend fun attach(
        source: SourceId,
        profile: ProfileId?,
        firstProfileName: String,
    ) {
        val existing: List<Profile> = profiles.profiles().first()
        val target = existing.firstOrNull { it.id == profile }
        when {
            target != null -> profiles.update(target.copy(sources = target.sources + source))
            existing.isEmpty() -> profiles.create(firstProfileName, ProfileColor.entries.first(), setOf(source))
        }
    }
}
