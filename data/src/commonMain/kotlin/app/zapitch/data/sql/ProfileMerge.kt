package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.ChangeKinds.CHANNEL_VIEW
import app.zapitch.data.sql.ChangeKinds.LIST_ORDER
import app.zapitch.data.sql.ChangeKinds.LOCK
import app.zapitch.data.sql.ChangeKinds.PROFILE
import app.zapitch.data.sql.ChangeKinds.PROFILE_NAME
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.SharedNames
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.SyncedProfile
import app.zapitch.domain.usecase.renumbered

/**
 * Does to profile [mine] what another device did to the same one, unless something later was done to it here. [sources]
 * says which source of this device each of the other's is.
 */
internal class ProfileMerge(
    private val db: ZapitchDatabase,
    private val mine: Mine,
    private val other: SyncedProfile,
    private val sources: Map<SourceId, SourceId>,
) {
    private val id = mine.id
    private val notes = SyncNotes(db)
    private val rows = ProfileRows(db)
    private val profiles = db.profileQueries
    private val theirs = other.profile.renumbered(sources)

    private fun myChanges(after: Long) =
        db.changeQueries
            .changesOfProfile(id, after)
            .executeAsList()
            .associateBy { ChoiceKey(it.sourceId, it.kind, it.item) }

    /** Gives what it's called from now on. */
    operator fun invoke(): SharedNames {
        val names = mine.names.mergedWith(other.names)
        val myAddedAt = notes.timeOf(PROFILE, mine.names.id.value)
        if (names != mine.names || other.addedAt > myAddedAt) {
            profiles.setProfileUid(names.id.value, id)
            notes.settle(PROFILE, mine.names.id.value, names, maxOf(myAddedAt, other.addedAt))
        }
        parts()
        choices()
        db.tidying { profiles.keepNewestWatched(id, SqlUserLibrary.MAX_WATCHED) }
        return names
    }

    /** What there's always one of. Of two that are as old, both devices pick the same. */
    private fun parts() {
        val changes = myChanges(after = Long.MAX_VALUE)

        fun part(
            kind: String,
            value: (CopiedProfile) -> String,
            take: () -> Unit,
        ) {
            val at = other.changes.find { it.kind == kind }?.at ?: 0
            val myAt = changes[ChoiceKey(0, kind, "")]?.at ?: 0
            if (at < myAt || (at == myAt && value(theirs) <= value(mine.parts))) return
            take()
            notes.note(id, 0, kind, "", removed = false, at)
        }
        part(
            PROFILE_NAME,
            { it.name + it.color.name },
        ) { profiles.updateProfile(theirs.name, theirs.color.name, id) }
        // One that's locked stays locked.
        part(LOCK, { profile -> profile.pin?.let { it.hash.toHexString() + profile.kids }.orEmpty() }) {
            rows.lock(id, theirs)
        }
        part(CHANNEL_VIEW, { "${it.channelView.ordinal}" }) { profiles.setChannelView(theirs.channelView.name, id) }
        part(LIST_ORDER, { "${it.myListOrder.ordinal}" }) { profiles.setMyListOrder(theirs.myListOrder.name, id) }
    }

    private fun choices() {
        val new = rows.choices(id, theirs).associateBy { it.key }
        val changed =
            other.changes
                .mapNotNull { change ->
                    // About a source this device doesn't have.
                    val source = if (change.source == null) 0 else sources[change.source]?.value
                    source?.let { ChoiceKey(it, change.kind, change.item) to change }
                }.toMap()
        if (new.isEmpty() && changed.values.none { it.removed }) return
        val my = rows.choices(id, rows.whole(id, mine.parts)).associateBy { it.key }
        val myChanges = myChanges(after = 0)
        for (key in changed.keys + new.keys) {
            val change = changed[key]
            val removed = change?.removed == true
            val choice = new[key]
            // Dropped there for its age, or of a kind this version doesn't know.
            if (choice == null && !removed) continue
            val at = change?.at ?: 0
            val here = my[key]
            val myAt = myChanges[key]?.at ?: if (here != null) 0 else NEVER
            val heavier = !removed && (here == null || (choice != null && choice.weight > here.weight))
            if (at < myAt || (at == myAt && !heavier)) continue
            when {
                !removed -> choice?.add?.invoke()
                here != null -> here.remove()
                else -> rows.forgetOldWatch(id, key)
            }
            notes.note(id, key.source, key.kind, key.item, removed, at)
        }
    }
}

/** The time of what neither is here nor was ever removed: before anything. */
private const val NEVER = -1L
