package app.zapitch.data.sql

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.port.ProfileCopies
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

public class SqlProfileCopies(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : ProfileCopies {
    private val queries = db.profileQueries
    private val rows = ProfileRows(db)

    override suspend fun read(): List<CopiedProfile> =
        withContext(ioDispatcher) { db.transactionWithResult { rows.all().values.toList() } }

    override suspend fun replaceWith(profiles: List<CopiedProfile>): Unit =
        withContext(ioDispatcher) {
            db.transaction {
                queries
                    .profiles()
                    .executeAsList()
                    .map { it.id }
                    .distinct()
                    .forEach(db::deleteProfile)
                profiles.forEach(::add)
            }
        }

    override suspend fun ids(): Map<ProfileId, SharedId> =
        withContext(ioDispatcher) {
            queries
                .profileUids { id, uid -> ProfileId(id) to SharedId(uid) }
                .executeAsList()
                .toMap()
        }

    override suspend fun restore(profiles: List<CopiedProfile>): Unit =
        withContext(ioDispatcher) {
            db.transaction {
                for (profile in profiles) {
                    val here = profile.id?.let { queries.profileWithUid(it.value).executeAsOneOrNull() }
                    if (here == null) add(profile) else replace(here, profile)
                }
            }
        }

    private fun add(profile: CopiedProfile) {
        queries.insertProfile(profile.name, profile.color.name, profile.id?.value)
        val id = queries.lastInsertedId().executeAsOne()
        rows.lock(id, profile)
        fill(id, profile)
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
