package app.zapitch.data.sql

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Sport
import app.zapitch.domain.port.FollowStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

public class SqlFollowStore(
    db: ZapitchDatabase,
    private val profile: ProfileId,
    private val ioDispatcher: CoroutineDispatcher,
) : FollowStore {
    private val queries = db.profileQueries

    override fun follows(): Flow<Follows> =
        combine(
            queries.followedTeams(profile.value).asFlow().mapToList(ioDispatcher),
            queries.followedSports(profile.value).asFlow().mapToList(ioDispatcher),
        ) { teams, sports ->
            Follows(teams.toSet(), Sport.entries.filter { it.name in sports }.toSet())
        }

    override suspend fun setTeam(
        team: String,
        followed: Boolean,
    ) {
        withContext(ioDispatcher) {
            if (followed) queries.followTeam(profile.value, team) else queries.unfollowTeam(profile.value, team)
        }
    }

    override suspend fun setSport(
        sport: Sport,
        followed: Boolean,
    ) {
        withContext(ioDispatcher) {
            if (followed) {
                queries.followSport(profile.value, sport.name)
            } else {
                queries.unfollowSport(profile.value, sport.name)
            }
        }
    }
}
