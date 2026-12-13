package app.zapitch.domain.usecase

import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Title
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.ProfileCopies
import app.zapitch.domain.port.SharedSources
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
    private val settings: PlaybackSettingsStore,
    private val shared: SharedSources,
) {
    /**
     * Gives the names of the sources that have no channels, as they couldn't be loaded. They're kept, as one provider
     * being down mustn't lose the rest, unless it's all of them: then it fails with the first one's reason.
     */
    public suspend operator fun invoke(copy: DeviceCopy): List<String> {
        require(copy.profiles.isNotEmpty() && copy.sources.isNotEmpty()) { "Nothing to copy" }
        val before = sources.sources().first()
        val accounts = before.associate { it.id to vault.load(it.id) }
        val loadedBefore = before.filter { it.refreshedAtEpochMillis > 0 }.map { it.id }
        val created = mutableListOf<SourceId>()
        val ids = mutableMapOf<SourceId, SourceId>()
        val failures = mutableListOf<Pair<String, ProviderException>>()
        var complete = false
        try {
            for (source in copy.sources) {
                val known = accounts.entries.firstOrNull { it.value == source.account && it.key !in ids.values }?.key
                val id = known ?: sources.create(source.name).also(created::add)
                ids[source.id] = id
                // One this device has channels of keeps those, if they can't be loaded again.
                load(id, source.account)?.takeIf { id !in loadedBefore }?.let { failures += source.name to it }
                if (known == null) {
                    vault.save(id, source.account)
                    guides.save(id, source.guides)
                }
            }
            if (failures.size == copy.sources.size) throw failures.first().second
            withContext(NonCancellable) {
                profiles.replaceWith(copy.profiles.map { it.renumbered(ids) })
                complete = true
                copy.preferences?.let {
                    val mine = settings.settings.value
                    settings.update(mine.copy(groupQualities = it.groupQualities, autoplayNext = it.autoplayNext))
                }
                for (source in copy.sources) {
                    val id = ids.getValue(source.id)
                    tidy { sources.rename(id, source.name) }
                    if (id !in created) tidy { guides.save(id, source.guides) }
                }
                (accounts.keys - ids.values.toSet()).forEach { tidy { remove(it) } }
                // Last, as it also forgets the removals above.
                tidy { shared.startOver(copy.sharedIds(ids)) }
            }
        } finally {
            if (!complete) withContext(NonCancellable) { created.forEach { remove(it) } }
        }
        return failures.map { it.first }
    }

    private fun DeviceCopy.sharedIds(ids: Map<SourceId, SourceId>): Map<SourceId, SharedId> =
        sources.mapNotNull { source -> source.shared?.let { ids.getValue(source.id) to it } }.toMap()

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

    /**
     * For after the profiles are replaced, when it's too late to say that nothing was changed: a Keychain that refuses
     * one thing mustn't stop the rest. What stays behind is tried again by the next copy.
     */
    private suspend fun tidy(step: suspend () -> Unit) {
        try {
            step()
        } catch (_: Exception) {
            // The copy itself is done.
        }
    }

    /** What belongs to a source that wasn't copied is left out. */
    private fun CopiedProfile.renumbered(ids: Map<SourceId, SourceId>): CopiedProfile {
        fun ChannelKey.renumbered() = ids[source]?.let { ChannelKey(it, id) }

        fun Title.renumbered() = ids[key.source]?.let { copy(key = key.copy(source = it)) }
        return copy(
            sources = sources.mapNotNull(ids::get).toSet(),
            groups = groups.mapNotNull { group -> ids[group.source]?.let { group.copy(source = it) } },
            favorites = favorites.mapNotNull { item -> item.channel.renumbered()?.let { item.copy(channel = it) } },
            recents = recents.mapNotNull { item -> item.channel.renumbered()?.let { item.copy(channel = it) } },
            variants = variants.mapNotNull { item -> item.channel.renumbered()?.let { item.copy(channel = it) } },
            myList = myList.mapNotNull { item -> item.title.renumbered()?.let { item.copy(title = it) } },
            watched = watched.mapNotNull { item -> item.title.renumbered()?.let { item.copy(title = it) } },
            reminders = reminders.mapNotNull { item -> item.channel.renumbered()?.let { item.copy(channel = it) } },
        )
    }
}
