package app.zapitch.domain.port

import app.zapitch.domain.model.GuideKey
import app.zapitch.domain.model.ProgrammeMatch
import kotlinx.coroutines.flow.Flow

public interface GuideReader : ProgrammeReader {
    /** Emits now, and again whenever a guide has been replaced. */
    public fun changes(): Flow<Unit>

    /** Countries with such channels. */
    public suspend fun groups(
        fromMillis: Long,
        toMillis: Long,
    ): List<String>

    /**
     * Programmes whose title contains [text], that haven't ended by [fromMillis], soonest first, on the channels the
     * profile shows. At most [limit].
     */
    public suspend fun search(
        text: String,
        fromMillis: Long,
        limit: Int,
    ): List<ProgrammeMatch>

    /** Channels that show something between the two. */
    public suspend fun covered(
        fromMillis: Long,
        toMillis: Long,
    ): Set<GuideKey>
}
