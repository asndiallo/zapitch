package app.zapitch.domain.port

import app.zapitch.domain.model.GuideKey
import app.zapitch.domain.model.Programme

public interface ProgrammeReader {
    /** Programmes that are on at some point between the two, in order. Channels without any are left out. */
    public suspend fun programmes(
        channels: Set<GuideKey>,
        fromMillis: Long,
        toMillis: Long,
    ): Map<GuideKey, List<Programme>>
}
