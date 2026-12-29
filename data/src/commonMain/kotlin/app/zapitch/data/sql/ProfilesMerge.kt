package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.ChangeKinds.PROFILE
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.DeviceChanges
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SharedNames
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.SyncedProfile

/** Merges the profiles of another device, inside the transaction of whoever calls. [sources] is as for one profile. */
internal class ProfilesMerge(
    private val db: ZapitchDatabase,
    private val theirs: DeviceChanges,
    private val sources: Map<SourceId, SourceId>,
    private val text: ProfileText,
) {
    private val notes = SyncNotes(db)
    private val profiles = MyProfiles(db)

    /**
     * Whether nothing can have been missed. Choices of a profile may have been heard when it was removed here, or
     * before it was known to be this one.
     */
    var whole = true
        private set

    private fun merge(
        mine: Mine,
        other: SyncedProfile,
        sources: Map<SourceId, SourceId>,
    ): Mine {
        val names = ProfileMerge(db, mine, other, sources)()
        if (names.all != mine.names.all) whole = false
        // As it is now: another of theirs may be the same one too.
        return profiles.one(mine.id)
    }

    operator fun invoke() {
        val mine = profiles.all().toMutableList()
        val known = mutableSetOf<SharedNames>()
        for (other in theirs.profiles) {
            val same = mine.filter { it.names.isSameAs(other.names) }
            if (same.isEmpty()) continue
            known += other.names
            mine -= same.toSet()
            mine += merge(same.reduce { first, second -> fold(second, first) }, other, sources)
        }
        val merged = theirs.profiles.flatMap { it.names.all }.toSet()
        val others =
            mine
                .filter { it.names.all.none(merged::contains) && !removed(it, theirs.removedProfiles) }
                .toMutableList()
        val removedHere = notes.removals(PROFILE, theirs.log)
        for (other in theirs.profiles.filter { it.names !in known }) {
            val same = others.find { it.parts.name == other.profile.name }
            if (same != null) {
                others -= same
                merge(same, other, sources)
                continue
            }
            val removal =
                other.names.all
                    .mapNotNull(removedHere::get)
                    .maxByOrNull { it.at }
            if (removal != null && removal.sinceMet && removal.at > other.addedAt) continue
            if (removal != null) whole = false
            add(other, maxOf(other.addedAt, removal?.at?.plus(1) ?: 0))
        }
    }

    /** Two here that another device knows to be one. */
    private fun fold(
        profile: Mine,
        into: Mine,
    ): Mine {
        val all = profiles.changed(profile)
        val same =
            db.catalogQueries
                .sourceUids { id, _ -> SourceId(id) }
                .executeAsList()
                .associateWith { it }
        val one = merge(into, all, same)
        db.deleteProfile(profile.id)
        // Removing it noted that, for a name that's now the other's.
        notes.settle(
            PROFILE,
            one.names.id.value,
            one.names,
            maxOf(notes.timeOf(PROFILE, one.names.id.value), all.addedAt),
        )
        return one
    }

    private fun removed(
        mine: Mine,
        theirs: Map<SharedId, Long>,
    ): Boolean {
        val at =
            mine.names.all
                .mapNotNull(theirs::get)
                .maxOrNull() ?: return false
        if (at <= notes.timeOf(PROFILE, mine.names.id.value)) return false
        db.removeProfile(mine.id, text)
        notes.settleRemoval(PROFILE, mine.names, at)
        return true
    }

    private fun add(
        theirs: SyncedProfile,
        addedAt: Long,
    ) {
        db.profileQueries.insertProfile(theirs.profile.name, theirs.profile.color.name, theirs.names.id.value)
        val id = db.profileQueries.lastInsertedId().executeAsOne()
        notes.settle(PROFILE, theirs.names.id.value, theirs.names, addedAt)
        val empty = emptyProfile(theirs.profile.name, theirs.profile.color)
        merge(Mine(id, theirs.names, empty), theirs.copy(addedAt = addedAt), sources)
    }
}
