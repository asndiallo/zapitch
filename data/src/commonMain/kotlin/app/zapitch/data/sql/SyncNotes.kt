package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.ChangeLog
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SharedNames
import app.zapitch.domain.port.SyncStore

/** As `Change.sq` notes what isn't a choice of a profile. Those are [ChoiceKey]s. */
internal object ChangeKinds {
    const val PROFILE = "profile"
    const val PROFILE_NAME = "profileName"
    const val LOCK = "lock"
    const val CHANNEL_VIEW = "channelView"
    const val LIST_ORDER = "myListOrder"
    const val SOURCE = "source"
    const val SOURCE_NAME = "sourceName"
    const val LOGIN = "login"
    const val GUIDES = "guides"
    const val PREFERENCES = "preferences"

    /** What there's always one of in a profile. */
    val PARTS = setOf(PROFILE_NAME, LOCK, CHANNEL_VIEW, LIST_ORDER)
}

/** When things changed and what they're called elsewhere, inside the transaction of whoever calls. */
internal class SyncNotes(
    db: ZapitchDatabase,
) {
    private val changes = db.changeQueries

    fun names(id: SharedId) =
        SharedNames(
            id,
            changes
                .formerUids(id.value)
                .executeAsList()
                .map(::SharedId)
                .toSet(),
        )

    fun timeOf(
        kind: String,
        item: String = "",
    ): Long = changes.changeOf(0, 0, kind, item).executeAsOneOrNull()?.at ?: 0

    /** Notes what another device did, as done when it was there, so it's as old on every device. */
    fun note(
        profile: Long,
        source: Long,
        kind: String,
        item: String,
        removed: Boolean,
        at: Long,
    ) {
        changes.note(profile, source, kind, item, if (removed) 1 else 0)
        changes.dateLast(at)
    }

    fun removals(
        kind: String,
        other: ChangeLog,
    ): Map<SharedId, SyncStore.Removal> {
        val metAt = changes.metAt(other.id).executeAsOneOrNull() ?: Long.MAX_VALUE
        return changes
            .removals()
            .executeAsList()
            .filter { it.kind == kind }
            .associate { SharedId(it.item) to SyncStore.Removal(it.at, sinceMet = it.id > metAt) }
    }

    /** For the one that was called [uid] here. */
    fun settle(
        kind: String,
        uid: String,
        names: SharedNames,
        addedAt: Long,
    ) {
        changes.forgetUid(kind, uid)
        changes.renameFormer(names.id.value, uid)
        names.former.forEach {
            changes.addFormer(it.value, names.id.value)
            changes.forgetUid(kind, it.value)
        }
        note(0, 0, kind, names.id.value, removed = false, addedAt)
    }

    fun settleRemoval(
        kind: String,
        names: SharedNames,
        at: Long,
    ) = names.all.forEach { note(0, 0, kind, it.value, removed = true, at) }
}
