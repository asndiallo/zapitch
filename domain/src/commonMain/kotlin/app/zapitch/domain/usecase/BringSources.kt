package app.zapitch.domain.usecase

import app.zapitch.domain.model.CopiedSource
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.SourceStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Has copied sources on this device, so that profiles that use them can follow. The channels are downloaded first, so
 * whatever goes wrong before the profiles are in place leaves this device as it was.
 */
public class BringSources(
    private val sources: SourceStore,
    private val vault: AccountVault,
    private val guides: GuideAddresses,
    private val refresh: RefreshSource,
    private val remove: RemoveSource,
) {
    /** The sources of this device before anything is brought, with their logins where they can be read. */
    internal class Here(
        val accounts: Map<SourceId, ProviderAccount?>,
        val loaded: Set<SourceId>,
    )

    internal class Brought(
        /** This device's number for each copied one. */
        val ids: Map<SourceId, SourceId>,
        val created: Set<SourceId>,
    )

    internal suspend fun here(): Here {
        val all = sources.sources().first()
        val loaded = all.filter { it.refreshedAtEpochMillis > 0 }.map { it.id }.toSet()
        return Here(all.associate { it.id to vault.load(it.id) }, loaded)
    }

    /**
     * [known] says which source of this device a copied one is, for those that are here. [place] puts the profiles in,
     * all or nothing; [finish] is for what follows, when it's too late to say that nothing was changed.
     *
     * Gives the names of the sources that have no channels, as they couldn't be loaded. They're kept, as one provider
     * being down mustn't lose the rest, unless it's all of them: then it fails with the first one's reason.
     */
    internal suspend operator fun invoke(
        copied: List<CopiedSource>,
        here: Here,
        known: Map<SourceId, SourceId>,
        reloadKnown: Boolean,
        place: suspend (Brought) -> Unit,
        finish: suspend (Brought) -> Unit,
    ): List<String> {
        val created = mutableSetOf<SourceId>()
        val ids = mutableMapOf<SourceId, SourceId>()
        val failures = mutableListOf<Pair<String, ProviderException>>()
        var complete = false
        try {
            for (source in copied) {
                val id = known[source.id] ?: sources.create(source.name).also(created::add)
                ids[source.id] = id
                // One this device has channels of keeps those, if they can't be loaded again.
                if (reloadKnown || id !in here.loaded) {
                    val account = here.accounts[id] ?: source.account
                    load(id, account)?.takeIf { id !in here.loaded }?.let { failures += source.name to it }
                }
                if (here.accounts[id] == null) vault.save(id, source.account)
                if (id in created) guides.save(id, source.guides)
            }
            if (failures.isNotEmpty() && failures.size == copied.size) throw failures.first().second
            withContext(NonCancellable) {
                val brought = Brought(ids, created)
                place(brought)
                complete = true
                finish(brought)
            }
        } finally {
            if (!complete) withContext(NonCancellable) { created.forEach { remove(it) } }
        }
        return failures.map { it.first }
    }

    private suspend fun load(
        source: SourceId,
        account: ProviderAccount,
    ): ProviderException? =
        try {
            refresh(source, account)
            null
        } catch (e: ProviderException) {
            e
        }
}

/** Which of [accounts]' sources has the login of each of these, none of them twice. */
internal fun List<CopiedSource>.withSameLogin(accounts: Map<SourceId, ProviderAccount?>): Map<SourceId, SourceId> {
    val free = accounts.toMutableMap()
    return mapNotNull { source ->
        val id = free.entries.firstOrNull { it.value == source.account }?.key
        id?.let {
            free -= it
            source.id to it
        }
    }.toMap()
}

/**
 * For after the profiles are in place, when it's too late to say that nothing was changed: a Keychain that refuses one
 * thing mustn't stop the rest. What stays behind is tried again by the next copy.
 */
internal suspend fun tidy(step: suspend () -> Unit) {
    try {
        step()
    } catch (_: Exception) {
        // The copy itself is done.
    }
}
