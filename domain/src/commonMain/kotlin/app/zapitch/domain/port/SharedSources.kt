package app.zapitch.domain.port

import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SourceId

/** Which of this device's sources are which of another's. */
public interface SharedSources {
    public suspend fun ids(): Map<SourceId, SharedId>

    /** Gives sources that were just made the ids they have elsewhere. */
    public suspend fun adopt(ids: Map<SourceId, SharedId>)
}
