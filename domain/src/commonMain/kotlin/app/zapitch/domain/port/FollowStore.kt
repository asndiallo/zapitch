package app.zapitch.domain.port

import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.Sport
import kotlinx.coroutines.flow.Flow

/** The teams and sports one profile follows. */
public interface FollowStore {
    public fun follows(): Flow<Follows>

    public suspend fun setTeam(
        team: String,
        followed: Boolean,
    )

    public suspend fun setSport(
        sport: Sport,
        followed: Boolean,
    )
}
