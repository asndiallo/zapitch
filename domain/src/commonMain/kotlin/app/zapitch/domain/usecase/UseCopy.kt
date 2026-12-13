package app.zapitch.domain.usecase

import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.CopiedSource
import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.ProfileCopies
import app.zapitch.domain.port.SourceStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Replaces this device's sources and profiles with another's. The channels are downloaded first, so whatever goes
 * wrong before the profiles are replaced leaves this device as it was.
 */
public class UseCopy(
    private val sources: SourceStore,
    private val vault: AccountVault,
    private val guides: GuideAddresses,
    private val profiles: ProfileCopies,
    private val refresh: RefreshSource,
    private val remove: RemoveSource,
) {
    /**
     * Gives the names of the sources whose channels couldn't be loaded. They're kept, as one provider being down
     * mustn't lose the rest, unless it's all of them: then it fails with the first one's reason.
     */
    public suspend operator fun invoke(copy: DeviceCopy): List<String> {
        require(copy.profiles.isNotEmpty() && copy.sources.isNotEmpty()) { "Nothing to copy" }
        val before = sources.sources().first().map { it.id }
        val accounts = before.associateWith { vault.load(it) }
        val created = mutableListOf<SourceId>()
        val ids = mutableMapOf<SourceId, SourceId>()
        val failures = mutableListOf<Pair<String, ProviderException>>()
        var complete = false
        try {
            for (source in copy.sources) {
                // One this device has already keeps its channels, if they can't be loaded again.
                val known = accounts.entries.firstOrNull { it.value == source.account && it.key !in ids.values }?.key
                val id = known ?: sources.create(source.name).also(created::add)
                ids[source.id] = id
                val failure = load(id, source.account)
                if (known == null) {
                    failure?.let { failures += source.name to it }
                    vault.save(id, source.account)
                }
            }
            if (failures.size == copy.sources.size) throw failures.first().second
            withContext(NonCancellable) {
                profiles.replaceWith(copy.profiles.map { it.renumbered(ids) })
                complete = true
                copy.sources.forEach { keep(ids.getValue(it.id), it) }
                (before - ids.values.toSet()).forEach { remove(it) }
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

    private suspend fun keep(
        id: SourceId,
        source: CopiedSource,
    ) {
        sources.rename(id, source.name)
        guides.save(id, source.guides)
    }

    /** What belongs to a source that wasn't copied is left out. */
    private fun CopiedProfile.renumbered(ids: Map<SourceId, SourceId>): CopiedProfile {
        fun ChannelKey.renumbered() = ids[source]?.let { ChannelKey(it, id) }
        return copy(
            sources = sources.mapNotNull(ids::get).toSet(),
            groups = groups.mapNotNull { group -> ids[group.source]?.let { group.copy(source = it) } },
            favorites = favorites.mapNotNull { item -> item.channel.renumbered()?.let { item.copy(channel = it) } },
            recents = recents.mapNotNull { item -> item.channel.renumbered()?.let { item.copy(channel = it) } },
            variants = variants.mapNotNull { item -> item.channel.renumbered()?.let { item.copy(channel = it) } },
        )
    }
}
