package app.zapitch.domain.usecase

import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.OnDemandSource
import app.zapitch.domain.port.SavedTitleDetails
import app.zapitch.domain.port.TitleDetailsStore
import app.zapitch.domain.port.TitleWriter
import kotlin.concurrent.Volatile

/**
 * What a title is about and its episodes. A provider can take several seconds to say, so what it said before is used,
 * however old, and [update] asks again for whoever is still looking.
 */
public class GetTitleDetails(
    private val provider: OnDemandSource,
    private val vault: AccountVault,
    private val writer: TitleWriter,
    private val store: TitleDetailsStore,
    private val clock: Clock,
) {
    /** The same title is asked for by its card, its page and then its player. */
    @Volatile
    private var last: Pair<TitleKey, SavedTitleDetails>? = null

    public suspend operator fun invoke(key: TitleKey): TitleDetails = known(key) ?: load(key)

    /** What's already here, without asking the provider. */
    public suspend fun known(key: TitleKey): TitleDetails? = saved(key)?.details

    /** Asks the provider whatever is saved. */
    public suspend fun load(key: TitleKey): TitleDetails {
        val account = vault.load(key.source) ?: throw ProviderException.InvalidLogin()
        val details = provider.details(account, key.kind, key.id)
        // An empty answer is a provider in trouble, and mustn't take the place of a good one.
        if (details == TitleDetails()) return details
        // Lists of movies carry no genre, so this is how a movie gets one.
        details.genre?.takeIf { it.isNotBlank() }?.let { writer.setGenre(key, it) }
        details.backdropUrl?.let { writer.setPicture(key, it) }
        val now = clock.epochMillis()
        last = key to SavedTitleDetails(details, now)
        store.save(key, details, now)
        return details
    }

    /** What changed since it was saved, or null when that's recent, nothing changed or the provider can't say. */
    public suspend fun update(key: TitleKey): TitleDetails? {
        val saved = saved(key) ?: return null
        // A time still to come was saved before the device's clock was set back.
        if (clock.epochMillis() - saved.atEpochMillis in 0 until recentMillis(key.kind)) return null
        return try {
            load(key).takeIf { it != saved.details && it != TitleDetails() }
        } catch (_: ProviderException) {
            null
        }
    }

    private suspend fun saved(key: TitleKey): SavedTitleDetails? {
        last?.takeIf { it.first == key }?.let { return it.second }
        return store.saved(key)?.also { last = key to it }
    }

    private companion object {
        const val HOUR_MILLIS = 60 * 60_000L

        /** A show gets new episodes; what a movie is about hardly changes. */
        fun recentMillis(kind: TitleKind): Long =
            when (kind) {
                TitleKind.Movie -> 7 * 24 * HOUR_MILLIS
                TitleKind.Show -> HOUR_MILLIS
            }
    }
}
