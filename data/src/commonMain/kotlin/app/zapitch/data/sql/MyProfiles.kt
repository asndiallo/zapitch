package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.sql.ChangeKinds.PROFILE
import app.zapitch.domain.model.ChoiceChange
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.SharedNames
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.SyncedProfile

/** A profile of this device. Of what it chose, only its sources are in [parts]: the rest is read when it's needed. */
internal class Mine(
    val id: Long,
    val names: SharedNames,
    val parts: CopiedProfile,
)

/** This device's profiles, with what they're called elsewhere and when what's in them changed. */
internal class MyProfiles(
    private val db: ZapitchDatabase,
) {
    private val notes = SyncNotes(db)
    private val rows = ProfileRows(db)

    fun all(): List<Mine> = rows.parts().map { (id, parts) -> Mine(id, notes.names(requireNotNull(parts.id)), parts) }

    fun one(id: Long): Mine = all().single { it.id == id }

    /** With only what was chosen [after] a change, or with everything when that's null. */
    fun changed(
        mine: Mine,
        after: Long? = null,
    ): SyncedProfile {
        val new = db.changeQueries.changesOfProfile(mine.id, after ?: 0).executeAsList()
        // Most of the time, there's nothing new.
        val chosen = after == null || new.any { it.kind !in ChangeKinds.PARTS }
        val profile = if (chosen) rows.whole(mine.id, mine.parts) else mine.parts
        val kept = new.map { ChoiceKey(it.sourceId, it.kind, it.item) }.toSet()
        return SyncedProfile(
            names = mine.names,
            addedAt = notes.timeOf(PROFILE, mine.names.id.value),
            profile = if (after == null) profile else profile.only(kept),
            changes =
                new.map {
                    val source = it.sourceId.takeIf { source -> source != 0L }?.let(::SourceId)
                    ChoiceChange(source, it.kind, it.item, it.at, removed = it.deleted != 0L)
                },
        )
    }
}
