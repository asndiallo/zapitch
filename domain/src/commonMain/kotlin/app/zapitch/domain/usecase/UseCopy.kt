package app.zapitch.domain.usecase

import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.ProfileCopies
import app.zapitch.domain.port.SharedSources
import app.zapitch.domain.port.SourceStore

/** Replaces this device's sources and profiles with another's, or leaves it as it was. */
public class UseCopy(
    private val bring: BringSources,
    private val sources: SourceStore,
    private val guides: GuideAddresses,
    private val profiles: ProfileCopies,
    private val remove: RemoveSource,
    private val settings: PlaybackSettingsStore,
    private val shared: SharedSources,
) {
    /** Gives the names of the sources that have no channels, as they couldn't be loaded. */
    public suspend operator fun invoke(copy: DeviceCopy): List<String> {
        require(copy.profiles.isNotEmpty() && copy.sources.isNotEmpty()) { "Nothing to copy" }
        val here = bring.here()
        val taken = mutableSetOf<SourceId>()
        return bring(
            copied = copy.sources,
            here = here,
            find = { source ->
                here.accounts.entries
                    .firstOrNull { it.value == source.account && it.key !in taken }
                    ?.key
                    ?.also(taken::add)
            },
            reloadKnown = true,
            place = { brought -> profiles.replaceWith(copy.profiles.map { it.renumbered(brought.ids) }) },
            finish = { brought -> finish(copy, here, brought) },
        )
    }

    private suspend fun finish(
        copy: DeviceCopy,
        here: BringSources.Here,
        brought: BringSources.Brought,
    ) {
        copy.preferences?.let(settings::use)
        for (source in copy.sources) {
            val id = brought.ids.getValue(source.id)
            tidy { sources.rename(id, source.name) }
            if (id !in brought.created) tidy { guides.save(id, source.guides) }
        }
        (here.accounts.keys - brought.ids.values.toSet()).forEach { tidy { remove(it) } }
        // Last, as it also forgets the removals above.
        tidy { shared.startOver(copy.sharedIds(brought.ids)) }
    }

    private fun DeviceCopy.sharedIds(ids: Map<SourceId, SourceId>): Map<SourceId, SharedId> =
        sources.mapNotNull { source -> source.shared?.let { ids.getValue(source.id) to it } }.toMap()
}
