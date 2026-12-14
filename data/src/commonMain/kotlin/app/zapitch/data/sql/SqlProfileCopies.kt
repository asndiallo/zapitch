package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SharedNames
import app.zapitch.domain.port.ProfileCopies
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public class SqlProfileCopies(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : ProfileCopies {
    private val queries = db.profileQueries
    private val rows = ProfileRows(db)
    private val notes = SyncNotes(db)

    override suspend fun read(): List<CopiedProfile> =
        withContext(ioDispatcher) { db.transactionWithResult { rows.all().values.toList() } }

    override suspend fun names(): Map<ProfileId, SharedNames> =
        withContext(ioDispatcher) { db.transactionWithResult { named() } }

    private fun named() =
        queries
            .profileUids()
            .executeAsList()
            .associate { ProfileId(it.id) to notes.names(SharedId(it.uid)) }

    override suspend fun restore(profiles: List<CopiedProfile>): Unit =
        withContext(ioDispatcher) {
            db.transaction {
                val here = named().flatMap { (id, names) -> names.all.map { it to id } }.toMap()
                val replaced = mutableSetOf<ProfileId>()
                for (profile in profiles) {
                    val mine = here[profile.id]
                    when {
                        mine == null -> add(profile, profile.id)

                        replaced.add(mine) -> replace(mine.value, profile)

                        // Its own id is now the other's.
                        else -> add(profile, id = null)
                    }
                }
            }
        }

    private fun add(
        profile: CopiedProfile,
        id: SharedId?,
    ) {
        queries.insertProfile(profile.name, profile.color.name, id?.value)
        val added = queries.lastInsertedId().executeAsOne()
        rows.lock(added, profile)
        fill(added, profile)
    }

    /** In its place, so whoever is watching with it stays there, and other devices see what changed in it. */
    private fun replace(
        id: Long,
        profile: CopiedProfile,
    ) {
        db.deleteChoices(id)
        queries.updateProfile(name = profile.name, color = profile.color.name, id = id)
        if (queries.pin(id).executeAsOne().pinHash == null) rows.lock(id, profile)
        fill(id, profile)
        // It's wanted, even if another device removed it and this one hasn't heard yet.
        db.changeQueries.note(0, 0, "profile", queries.uid(id).executeAsOne(), deleted = 0)
    }

    private fun fill(
        id: Long,
        profile: CopiedProfile,
    ) {
        queries.setChannelView(profile.channelView.name, id)
        queries.setMyListOrder(profile.myListOrder.name, id)
        rows.choices(id, profile).forEach { it.add() }
    }
}
