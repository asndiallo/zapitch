package app.zapitch.core

import app.zapitch.domain.model.ChangeLog
import app.zapitch.domain.model.ChoiceChange
import app.zapitch.domain.model.DeviceChanges
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SharedNames
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.SourceTimes
import app.zapitch.domain.model.SyncedProfile
import app.zapitch.domain.model.SyncedSource
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * [DeviceChanges] as text, the same on every platform. Like a [CopyText], it holds logins and only ever travels
 * encrypted, what a newer version adds is ignored, and [FORMAT] changes when an older one couldn't make sense of the
 * rest.
 */
public object ChangesText {
    private const val FORMAT = 1

    private val json = Json { ignoreUnknownKeys = true }

    public fun of(changes: DeviceChanges): String =
        json.encodeToString(
            ChangesDto(
                format = FORMAT,
                log = changes.log.id,
                upTo = changes.upTo,
                sources = changes.sources.map(::SyncedSourceDto),
                profiles = changes.profiles.map(::SyncedProfileDto),
                removedSources = changes.removedSources.mapKeys { it.key.value },
                removedProfiles = changes.removedProfiles.mapKeys { it.key.value },
                preferences = changes.preferences?.let(::PreferencesDto),
                preferencesAt = changes.preferencesAt,
            ),
        )

    /** Null when [text] is damaged or of a format this version doesn't know. */
    public fun changes(text: String): DeviceChanges? =
        try {
            json.decodeFromString<ChangesDto>(text).takeIf { it.format == FORMAT }?.let { dto ->
                DeviceChanges(
                    log = ChangeLog(dto.log),
                    upTo = dto.upTo,
                    sources = dto.sources.map { it.toSource() },
                    profiles = dto.profiles.map { it.toProfile() },
                    removedSources = dto.removedSources.mapKeys { SharedId(it.key) },
                    removedProfiles = dto.removedProfiles.mapKeys { SharedId(it.key) },
                    preferences = dto.preferences?.toPreferences(),
                    preferencesAt = dto.preferencesAt,
                )
            }
        } catch (_: IllegalArgumentException) {
            null
        }
}

@Serializable
private class ChangesDto(
    val format: Int,
    val log: String,
    val upTo: Long,
    val sources: List<SyncedSourceDto>,
    val profiles: List<SyncedProfileDto>,
    val removedSources: Map<String, Long>,
    val removedProfiles: Map<String, Long>,
    val preferences: PreferencesDto?,
    val preferencesAt: Long,
)

@Serializable
private class NamesDto(
    val id: String,
    val former: List<String>,
) {
    constructor(names: SharedNames) : this(names.id.value, names.former.map { it.value })

    fun toNames() = SharedNames(SharedId(id), former.map(::SharedId).toSet())
}

/** [account] is a [StoredText]. */
@Serializable
private class SyncedSourceDto(
    val id: Long,
    val names: NamesDto,
    val name: String,
    val account: String?,
    val guides: List<String>,
    val addedAt: Long,
    val nameAt: Long,
    val loginAt: Long,
    val guidesAt: Long,
) {
    constructor(source: SyncedSource) : this(
        source.id.value,
        NamesDto(source.names),
        source.name,
        source.account?.let(StoredText::of),
        source.guides,
        source.at.added,
        source.at.name,
        source.at.login,
        source.at.guides,
    )

    /** A login of a kind this version doesn't know is one it can't use yet. */
    fun toSource() =
        SyncedSource(
            SourceId(id),
            names.toNames(),
            name,
            account?.let(StoredText::account),
            guides,
            SourceTimes(addedAt, nameAt, loginAt, guidesAt),
        )
}

@Serializable
private class SyncedProfileDto(
    val names: NamesDto,
    val addedAt: Long,
    val profile: ProfileDto,
    val changes: List<ChangeDto>,
) {
    constructor(synced: SyncedProfile) :
        this(NamesDto(synced.names), synced.addedAt, ProfileDto(synced.profile), synced.changes.map(::ChangeDto))

    fun toProfile() = SyncedProfile(names.toNames(), addedAt, profile.toProfile(), changes.map { it.toChange() })
}

@Serializable
private class ChangeDto(
    val source: Long? = null,
    val kind: String,
    val item: String = "",
    val at: Long,
    val removed: Boolean = false,
) {
    constructor(change: ChoiceChange) :
        this(change.source?.value, change.kind, change.item, change.at, change.removed)

    fun toChange() = ChoiceChange(source?.let(::SourceId), kind, item, at, removed)
}
