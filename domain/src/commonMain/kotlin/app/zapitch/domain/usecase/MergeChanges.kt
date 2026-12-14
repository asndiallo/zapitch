package app.zapitch.domain.usecase

import app.zapitch.domain.model.DeviceChanges
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.SourceTimes
import app.zapitch.domain.model.SyncedSource
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.SourceStore
import app.zapitch.domain.port.SyncStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Does here what was done on another device, unless something later was done to the same thing here. Both end up the
 * same once each has merged the other's, in either order, and doing it twice changes nothing more. So one that's cut
 * short only has to be done again.
 *
 * Nothing is asked of a provider: someone may be watching, and it may allow one connection.
 */
public class MergeChanges(
    private val store: SyncStore,
    private val sources: SourceStore,
    private val vault: AccountVault,
    private val guides: GuideAddresses,
    private val remove: RemoveSource,
    private val settings: PlaybackSettingsStore,
) {
    /** Gives the sources whose channels are to be loaded, as they're new here or have another login. */
    public suspend operator fun invoke(changes: DeviceChanges): Set<SourceId> {
        if (changes.log == store.heard().by) return emptySet()
        return withContext(NonCancellable) {
            val here = store.meet(changes.log)
            val merge = SourceMerge(changes, here)
            merge()
            store.merge(changes, merge.ids, complete = merge.complete)
            changes.preferences?.takeIf { changes.preferencesAt > here.preferencesAt }?.let {
                settings.use(it)
                store.settlePreferences(changes.preferencesAt)
            }
            merge.toLoad
        }
    }

    private inner class SourceMerge(
        private val changes: DeviceChanges,
        private val here: SyncStore.Here,
    ) {
        /** This device's number for each of the other's. */
        val ids = mutableMapOf<SourceId, SourceId>()
        val toLoad = mutableSetOf<SourceId>()
        var complete = true

        suspend operator fun invoke() {
            val mine =
                here.sources
                    .map {
                        it.copy(
                            account = vault.load(it.id),
                            guides = guides.of(it.id),
                        )
                    }.toMutableList()
            val known = mutableSetOf<SourceId>()
            for (theirs in changes.sources) {
                // First one whose login can be read, as the others go.
                val same = mine.filter { it.names.isSameAs(theirs.names) }.sortedBy { it.account == null }
                if (same.isEmpty()) continue
                known += theirs.id
                val merged = merge(theirs, same.reduce { first, second -> fold(second, first) })
                mine -= same.toSet()
                // Again for the next, which may be the same one too.
                mine += merged
            }
            val others = mine.filter { it.id !in ids.values && !removed(it) }.toMutableList()
            for (theirs in changes.sources.filter { it.id !in known }) {
                // Each device was given the login on its own.
                val same = others.find { it.account != null && it.account == theirs.account }
                if (same != null) others -= same
                if (same != null) merge(theirs, same) else add(theirs)
            }
        }

        /** Two here that another device knows to be one. */
        private suspend fun fold(
            source: SyncedSource,
            into: SyncedSource,
        ): SyncedSource {
            hearAgain()
            store.fold(source.id, into.id)
            remove(source.id)
            val one =
                into.copy(
                    names = into.names.mergedWith(source.names),
                    at = into.at.copy(added = maxOf(into.at.added, source.at.added)),
                )
            store.settle(one.id, one.names, one.at)
            return one
        }

        /** Choices about a source may have been heard before it was here, or before it was known to be this one. */
        private suspend fun hearAgain() {
            store.hearAgain()
            complete = false
        }

        private suspend fun removed(mine: SyncedSource): Boolean {
            val at =
                mine.names.all
                    .mapNotNull(changes.removedSources::get)
                    .maxOrNull() ?: return false
            if (at <= mine.at.added) return false
            remove(mine.id)
            store.settleRemoval(mine.names, at)
            return true
        }

        private suspend fun add(theirs: SyncedSource) {
            val removal =
                theirs.names.all
                    .mapNotNull(here.removedSources::get)
                    .maxByOrNull { it.at }
            if (removal != null && removal.sinceMet && removal.at > theirs.at.added) return
            if (theirs.account == null) {
                complete = false
                return
            }
            val id = sources.create(theirs.name)
            var kept = false
            try {
                vault.save(id, theirs.account)
                guides.save(id, theirs.guides)
                val added = maxOf(theirs.at.added, removal?.at?.plus(1) ?: 0)
                store.settle(id, theirs.names, theirs.at.copy(added = added))
                kept = true
            } finally {
                if (!kept) tidy { remove(id) }
            }
            ids[theirs.id] = id
            toLoad += id
            if (removal != null) hearAgain()
        }

        private suspend fun merge(
            theirs: SyncedSource,
            mine: SyncedSource,
        ): SyncedSource {
            val id = mine.id
            ids[theirs.id] = id
            val rename = theirs.at.name > mine.at.name || (theirs.at.name == mine.at.name && theirs.name < mine.name)
            if (rename) sources.rename(id, theirs.name)
            val login = theirs.account?.takeIf { it.replaces(mine, theirs.at.login) }
            if (login != null) {
                if (login != mine.account) {
                    vault.save(id, login)
                    toLoad += id
                }
            }
            // Of two that were there before either was noted, one that has any.
            val guide =
                theirs.at.guides > mine.at.guides ||
                    (theirs.at.guides == mine.at.guides && mine.guides.isEmpty() && theirs.guides.isNotEmpty())
            if (guide && theirs.guides != mine.guides) guides.save(id, theirs.guides)
            val at =
                SourceTimes(
                    added = maxOf(mine.at.added, theirs.at.added),
                    name = if (rename) theirs.at.name else mine.at.name,
                    login = if (login != null) theirs.at.login else mine.at.login,
                    guides = if (guide) theirs.at.guides else mine.at.guides,
                )
            val names = mine.names.mergedWith(theirs.names)
            if (names.all != mine.names.all) hearAgain()
            if (at != mine.at || names != mine.names) store.settle(id, names, at)
            return mine.copy(
                names = names,
                name = if (rename) theirs.name else mine.name,
                account = login ?: mine.account,
                guides = if (guide) theirs.guides else mine.guides,
                at = at,
            )
        }

        /** Of two that were there before either was noted, each device keeps its own, which works there. */
        private fun ProviderAccount.replaces(
            mine: SyncedSource,
            at: Long,
        ) = mine.account == null || at > mine.at.login || (at == mine.at.login && this == mine.account)
    }
}
