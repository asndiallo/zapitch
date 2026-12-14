package app.zapitch.domain.usecase

import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.CopiedSource
import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SharedNames
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.ProfileCopies
import app.zapitch.domain.port.ProfileStore
import app.zapitch.domain.port.SharedSources
import kotlinx.coroutines.flow.first

/**
 * Puts profiles of a backup back, with the sources they use, or leaves this device as it was. What isn't
 * restored stays: other profiles, other sources, and the login of a source that's already here, which is newer
 * than the backup's.
 */
public class RestoreProfiles(
    private val bring: BringSources,
    private val profiles: ProfileCopies,
    private val store: ProfileStore,
    private val settings: PlaybackSettingsStore,
    private val shared: SharedSources,
) {
    /** The profiles of this device, which one restored with the same id would replace. */
    public suspend fun here(): Map<SharedId, Profile> {
        val names = profiles.names()
        return store
            .profiles()
            .first()
            .flatMap { profile -> names[profile.id]?.all.orEmpty().map { it to profile } }
            .toMap()
    }

    /**
     * Gives the names of the sources that have no channels, as they couldn't be loaded. A profile that's here can't be
     * replaced by one that isn't whole ([DeviceCopy.isWhole]).
     */
    public suspend operator fun invoke(
        backup: DeviceCopy,
        chosen: List<CopiedProfile>,
    ): List<String> {
        require(chosen.isNotEmpty()) { "Nothing to restore" }
        val mine =
            profiles
                .names()
                .values
                .flatMap { it.all }
                .toSet()
        require(chosen.none { it.id in mine && !backup.isWhole(it) }) { "Would lose a source" }
        val first = mine.isEmpty()
        val used = chosen.flatMap { it.sources }.toSet()
        val copied = backup.sources.filter { it.id in used }
        val here = bring.here()
        return bring(
            copied = copied,
            here = here,
            known = copied.knownAs(shared.names(), here),
            place = { brought -> profiles.restore(chosen.map { it.renumbered(brought.ids) }) },
            finish = { brought ->
                tidy { shared.adopt(copied.newIds(brought)) }
                if (first) backup.preferences?.let(settings::use)
            },
        )
    }

    /**
     * By their ids first, as a login may have changed since the backup. Only what's left is looked for by login, so
     * none takes a source that is another one, moved to the address the first had.
     */
    private fun List<CopiedSource>.knownAs(
        names: Map<SourceId, SharedNames>,
        here: BringSources.Here,
    ): Map<SourceId, SourceId> {
        val mine = names.flatMap { (source, named) -> named.all.map { it to source } }.toMap()
        val same = mapNotNull { source -> source.shared?.let(mine::get)?.let { source.id to it } }.toMap()
        val others = here.accounts - same.values.toSet()
        return same + filter { it.id !in same }.withSameLogin(others)
    }

    private fun List<CopiedSource>.newIds(brought: BringSources.Brought): Map<SourceId, SharedId> =
        mapNotNull { source ->
            val id = brought.ids.getValue(source.id)
            source.shared?.takeIf { id in brought.created }?.let { id to it }
        }.toMap()
}
