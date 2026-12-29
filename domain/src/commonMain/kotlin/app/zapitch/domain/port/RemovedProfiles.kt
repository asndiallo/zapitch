package app.zapitch.domain.port

import app.zapitch.domain.model.RemovedProfile
import app.zapitch.domain.model.SharedId
import kotlinx.coroutines.flow.Flow

/** Profiles removed on this device, or on another it's kept the same as, with everything they had. */
public interface RemovedProfiles {
    /** Last removed first. */
    public fun all(): Flow<List<RemovedProfile>>

    /**
     * With its PIN and all it chose, except from sources that are gone. Other devices get it back too. False when what
     * was kept can't be read.
     */
    public suspend fun bringBack(id: SharedId): Boolean

    /** For good. */
    public suspend fun forgetBefore(epochMillis: Long)
}
