package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.Profiles
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.ProfileStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

public class SqlProfileStore(
    private val db: ZapitchDatabase,
    private val ioDispatcher: CoroutineDispatcher,
    private val text: ProfileText,
) : ProfileStore {
    private val queries = db.profileQueries

    override fun profiles(): Flow<List<Profile>> =
        queries
            .profiles()
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.groupBy { it.id }.values.map(::toProfile) }

    override suspend fun create(
        name: String,
        color: ProfileColor,
        sources: Set<SourceId>,
    ): ProfileId =
        withContext(ioDispatcher) {
            queries.transactionWithResult {
                queries.insertProfile(name, color.name, uid = null)
                ProfileId(queries.lastInsertedId().executeAsOne()).also { attach(it, sources) }
            }
        }

    override suspend fun update(profile: Profile): Unit =
        withContext(ioDispatcher) {
            queries.transaction {
                queries.updateProfile(name = profile.name, color = profile.color.name, id = profile.id.value)
                // Not all of them: those that stay haven't changed.
                queries.keepSources(profile.id.value, profile.sources.map { it.value })
                attach(profile.id, profile.sources)
            }
        }

    override suspend fun remove(profile: ProfileId): Unit =
        withContext(ioDispatcher) {
            db.transaction { db.removeProfile(profile.value, text) }
        }

    private fun attach(
        profile: ProfileId,
        sources: Set<SourceId>,
    ) = sources.forEach { queries.addSource(profile.value, it.value) }

    /** One row per source, or a single row without one. */
    private fun toProfile(rows: List<Profiles>): Profile {
        val first = rows.first()
        return Profile(
            id = ProfileId(first.id),
            name = first.name,
            color = ProfileColor.entries.firstOrNull { it.name == first.color } ?: ProfileColor.entries.first(),
            sources = rows.mapNotNull { row -> row.sourceId?.let(::SourceId) }.toSet(),
            hasPin = first.hasPin,
            kids = first.kids != 0L,
        )
    }
}

/** With everything it chose. */
internal fun ZapitchDatabase.deleteProfile(id: Long) {
    deleteChoices(id)
    profileQueries.deleteProfile(id)
}

/** Everything a profile chose, its sources too. */
internal fun ZapitchDatabase.deleteChoices(id: Long) {
    with(profileQueries) {
        removeSources(id)
        deleteSelectionsOfProfile(id)
        deleteFavoritesOfProfile(id)
        deleteRecentsOfProfile(id)
        deleteChosenVariantsOfProfile(id)
        deleteFollowedTeams(id)
        deleteFollowedSports(id)
        deleteRemindersOfProfile(id)
    }
    with(titleQueries) {
        deleteWatchOfProfile(id)
        deleteMyListOfProfile(id)
    }
}
