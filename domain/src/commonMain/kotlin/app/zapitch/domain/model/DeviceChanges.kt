package app.zapitch.domain.model

import kotlin.jvm.JvmInline

/** Names one device's changes, which it numbers. It's another log once the device starts over. */
@JvmInline
public value class ChangeLog(
    public val id: String,
)

/** What a device says to ask another for its changes: who is asking, and how far it has heard each other device. */
public data class Heard(
    val by: ChangeLog,
    val upTo: Map<ChangeLog, Long> = emptyMap(),
)

/**
 * What a device tells another to keep both the same. Its sources and profiles are always all here, as there are few,
 * but only the choices that changed since the other last heard of it.
 *
 * Every change says when it was made, in epoch milliseconds, and the latest wins. What was there before changes were
 * noted is as old as can be: 0.
 */
public data class DeviceChanges(
    val log: ChangeLog,
    /** The number of the last change that's in it. */
    val upTo: Long,
    val sources: List<SyncedSource>,
    val profiles: List<SyncedProfile>,
    /** When each was removed, since the two met: what was removed here before isn't to be erased there. */
    val removedSources: Map<SharedId, Long> = emptyMap(),
    val removedProfiles: Map<SharedId, Long> = emptyMap(),
    /** Null from a device that doesn't say. */
    val preferences: CopiedPreferences? = null,
    val preferencesAt: Long = 0,
)

/** [id] is the sending device's number, which its profiles use for it. */
public data class SyncedSource(
    val id: SourceId,
    val names: SharedNames,
    val name: String,
    /** Null when the sending device can't read it. */
    val account: ProviderAccount?,
    val guides: List<String>,
    val at: SourceTimes,
) {
    /** A guide's address can carry a personal key. */
    override fun toString(): String = "SyncedSource(redacted)"
}

/** When a source was added, and each part of it last changed. */
public data class SourceTimes(
    val added: Long = 0,
    val name: Long = 0,
    val login: Long = 0,
    val guides: Long = 0,
)

public data class SyncedProfile(
    val names: SharedNames,
    val addedAt: Long,
    /** Whole, except that it only has the choices that changed. */
    val profile: CopiedProfile,
    /** When each part and choice of it changed, and those removed. One without is from before changes were noted. */
    val changes: List<ChoiceChange>,
)

/** Something done to the choice that is [item] among a profile's [kind] of choices. */
public data class ChoiceChange(
    /** Null when it isn't about one. */
    val source: SourceId?,
    val kind: String,
    val item: String,
    val at: Long,
    val removed: Boolean,
)
