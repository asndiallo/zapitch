package app.zapitch.domain.port

import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.SourceId
import kotlinx.coroutines.flow.Flow

public interface ProfileStore {
    public fun profiles(): Flow<List<Profile>>

    public suspend fun create(
        name: String,
        color: ProfileColor,
        sources: Set<SourceId>,
    ): ProfileId

    public suspend fun update(profile: Profile)

    /** Also erases the profile's favorites, history and selections. */
    public suspend fun remove(profile: ProfileId)
}
