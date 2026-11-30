package app.zapitch.domain.port

import app.zapitch.domain.model.GuideKey
import app.zapitch.domain.model.Programme
import kotlinx.coroutines.flow.Flow

public interface GuideReader {
    /** Emits now, and again whenever a guide has been replaced. */
    public fun changes(): Flow<Unit>

    /** Programmes that are on at some point between the two, in order. Channels without any are left out. */
    public suspend fun programmes(
        channels: Set<GuideKey>,
        fromMillis: Long,
        toMillis: Long,
    ): Map<GuideKey, List<Programme>>

    /** Countries with such channels. */
    public suspend fun groups(
        fromMillis: Long,
        toMillis: Long,
    ): List<String>

    /** Channels that show something between the two. */
    public suspend fun covered(
        fromMillis: Long,
        toMillis: Long,
    ): Set<GuideKey>
}
