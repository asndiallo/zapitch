package app.zapitch.core

import app.zapitch.domain.model.ChangeLog
import app.zapitch.domain.model.ChoiceChange
import app.zapitch.domain.model.DeviceChanges
import app.zapitch.domain.model.Heard
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SharedNames
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.SourceTimes
import app.zapitch.domain.model.SyncedProfile
import app.zapitch.domain.model.SyncedSource
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What one device says to another: how far it has heard it, and what's new here. */
internal class SyncMessage(
    val heard: Heard,
    /** Null in the first message, before the other has said how far it heard this device. */
    val changes: DeviceChanges?,
)

/**
 * [SyncMessage] as text, the same on every platform. Like a [CopyText], it holds logins and only ever travels
 * encrypted, what a newer version adds is ignored, and [FORMAT] changes when an older one couldn't make sense of the
 * rest.
 */
internal object SyncText {
    private const val FORMAT = 1

    private val json = Json { ignoreUnknownKeys = true }

    fun of(message: SyncMessage): String =
        json.encodeToString(
            MessageDto(
                format = FORMAT,
                by = message.heard.by.id,
                heard = message.heard.upTo.mapKeys { it.key.id },
                changes = message.changes?.let(::ChangesDto),
            ),
        )

    /** Null when [text] is damaged or of a format this version doesn't know. */
    fun message(text: String): SyncMessage? =
        try {
            json.decodeFromString<MessageDto>(text).takeIf { it.format == FORMAT }?.let { dto ->
                val by = ChangeLog(dto.by)
                SyncMessage(Heard(by, dto.heard.mapKeys { ChangeLog(it.key) }), dto.changes?.toChanges(by))
            }
        } catch (_: IllegalArgumentException) {
            null
        }
}

@Serializable
private class MessageDto(
    val format: Int,
    val by: String,
    val heard: Map<String, Long>,
    val changes: ChangesDto? = null,
)

@Serializable
private class ChangesDto(
    val upTo: Long,
    val sources: List<SyncedSourceDto>,
    val profiles: List<SyncedProfileDto>,
    val removedSources: Map<String, Long>,
    val removedProfiles: Map<String, Long>,
    val preferences: PreferencesDto?,
    val preferencesAt: Long,
) {
    constructor(changes: DeviceChanges) : this(
        upTo = changes.upTo,
        sources = changes.sources.map(::SyncedSourceDto),
        profiles = changes.profiles.map(::SyncedProfileDto),
        removedSources = changes.removedSources.mapKeys { it.key.value },
        removedProfiles = changes.removedProfiles.mapKeys { it.key.value },
        preferences = changes.preferences?.let(::PreferencesDto),
        preferencesAt = changes.preferencesAt,
    )

    fun toChanges(log: ChangeLog) =
        DeviceChanges(
            log = log,
            upTo = upTo,
            sources = sources.map { it.toSource() },
            profiles = profiles.map { it.toProfile() },
            removedSources = removedSources.mapKeys { SharedId(it.key) },
            removedProfiles = removedProfiles.mapKeys { SharedId(it.key) },
            preferences = preferences?.toPreferences(),
            preferencesAt = preferencesAt,
        )
}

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
