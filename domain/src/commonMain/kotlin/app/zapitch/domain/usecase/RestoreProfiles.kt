package app.zapitch.domain.usecase

import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.CopiedSource
import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.ProfileCopies
import app.zapitch.domain.port.SharedSources

/**
 * Puts profiles of a backup back, with the sources they use, or leaves this device as it was. Unlike [UseCopy], what
 * isn't restored stays: other profiles, other sources, and the login of a source that's already here, which is newer
 * than the backup's.
 */
public class RestoreProfiles(
    private val bring: BringSources,
    private val profiles: ProfileCopies,
    private val settings: PlaybackSettingsStore,
    private val shared: SharedSources,
) {
    /** The profiles of this device, which one restored with the same id would replace. */
    public suspend fun here(): Set<SharedId> = profiles.ids()

    /** Gives the names of the sources that have no channels, as they couldn't be loaded. */
    public suspend operator fun invoke(
        backup: DeviceCopy,
        chosen: List<CopiedProfile>,
    ): List<String> {
        require(chosen.isNotEmpty()) { "Nothing to restore" }
        val first = profiles.ids().isEmpty()
        val used = chosen.flatMap { it.sources }.toSet()
        val copied = backup.sources.filter { it.id in used }
        val here = bring.here()
        val ids = shared.ids()
        return bring(
            copied = copied,
            here = here,
            find = { it.knownAs(ids, here) },
            reloadKnown = false,
            place = { brought -> profiles.restore(chosen.map { it.renumbered(brought.ids) }) },
            finish = { brought ->
                tidy { shared.adopt(copied.newIds(brought)) }
                if (first) backup.preferences?.let(settings::use)
            },
        )
    }

    /** By its id first, as its login may have changed since the backup. */
    private fun CopiedSource.knownAs(
        ids: Map<SourceId, SharedId>,
        here: BringSources.Here,
    ): SourceId? =
        ids.entries.firstOrNull { it.value == shared }?.key
            ?: here.accounts.entries
                .firstOrNull { it.value == account }
                ?.key

    private fun List<CopiedSource>.newIds(brought: BringSources.Brought): Map<SourceId, SharedId> =
        mapNotNull { source ->
            val id = brought.ids.getValue(source.id)
            source.shared?.takeIf { id in brought.created }?.let { id to it }
        }.toMap()
}
