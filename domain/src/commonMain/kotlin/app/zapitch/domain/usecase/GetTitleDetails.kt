package app.zapitch.domain.usecase

import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.OnDemandSource
import app.zapitch.domain.port.TitleWriter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Remembers recent answers, because a show's episodes can take several seconds to load. */
public class GetTitleDetails(
    private val provider: OnDemandSource,
    private val vault: AccountVault,
    private val writer: TitleWriter,
) {
    private val lock = Mutex()
    private val recent = LinkedHashMap<TitleKey, TitleDetails>()

    public suspend operator fun invoke(key: TitleKey): TitleDetails {
        lock.withLock { recent[key] }?.let { return it }
        val account = vault.load(key.source) ?: throw ProviderException.InvalidLogin()
        val details = provider.details(account, key.kind, key.id)
        // Lists of movies carry no genre, so this is how a movie gets one.
        details.genre?.takeIf { it.isNotBlank() }?.let { writer.setGenre(key, it) }
        details.backdropUrl?.let { writer.setPicture(key, it) }
        lock.withLock {
            recent[key] = details
            if (recent.size > MAX_REMEMBERED) recent.remove(recent.keys.first())
        }
        return details
    }

    private companion object {
        const val MAX_REMEMBERED = 30
    }
}
