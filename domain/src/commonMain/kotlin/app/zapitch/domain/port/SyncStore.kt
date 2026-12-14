package app.zapitch.domain.port

import app.zapitch.domain.model.ChangeLog
import app.zapitch.domain.model.DeviceChanges
import app.zapitch.domain.model.Heard
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SharedNames
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.SourceTimes
import app.zapitch.domain.model.SyncedSource
import kotlinx.coroutines.flow.Flow

/** The part of syncing that's in the database. Logins, guide addresses and settings are kept elsewhere. */
public interface SyncStore {
    /** The number of the last change here. */
    public fun lastChange(): Flow<Long>

    public suspend fun heard(): Heard

    /** For the device that asks. Without what's kept elsewhere. */
    public suspend fun changes(heard: Heard): DeviceChanges

    /** This device's own, to compare with those of [other], which it knows from now on. */
    public suspend fun meet(other: ChangeLog): Here

    /** Once [source] is what another device has: what both call it, and when that was done there. */
    public suspend fun settle(
        source: SourceId,
        names: SharedNames,
        at: SourceTimes,
    )

    /** Makes the channels and guide of [source] out of date, as it gets another login. They're loaded when it's next used. */
    public suspend fun loadAgain(source: SourceId)

    /** The same for only its guide, as it gets other addresses. */
    public suspend fun loadGuideAgain(source: SourceId)

    /** Once a source was removed here because it was on another device, [at]. */
    public suspend fun settleRemoval(
        names: SharedNames,
        at: Long,
    )

    /**
     * Gives [into] all that profiles chose from [source]: another device knows that the two are one. [source] is still
     * to be removed.
     */
    public suspend fun fold(
        source: SourceId,
        into: SourceId,
    )

    /** Asks every device for everything again, for what was heard about a source when it couldn't be kept. */
    public suspend fun hearAgain()

    public suspend fun settlePreferences(at: Long)

    /**
     * Merges the profiles of [changes], all or nothing. [sources] says which source of this device each of the other's
     * is. Unless it's all of them, the other device hasn't been heard in full, and will be asked the same again.
     */
    public suspend fun merge(
        changes: DeviceChanges,
        sources: Map<SourceId, SourceId>,
        complete: Boolean,
    )

    public class Here(
        /** Without their logins and guides. */
        public val sources: List<SyncedSource>,
        public val removedSources: Map<SharedId, Removal>,
        public val preferencesAt: Long,
    )

    /** Unless it was [sinceMet], having it again is what the two devices want. */
    public class Removal(
        public val at: Long,
        public val sinceMet: Boolean,
    )
}
