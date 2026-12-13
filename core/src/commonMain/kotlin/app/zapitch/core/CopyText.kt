package app.zapitch.core

import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.CopiedFavorite
import app.zapitch.domain.model.CopiedGroup
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.CopiedRecent
import app.zapitch.domain.model.CopiedSource
import app.zapitch.domain.model.CopiedVariant
import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.model.HashedPin
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.SourceId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

/**
 * A [DeviceCopy] as text, the same on every platform. It holds logins, so it only ever travels encrypted. What a newer
 * version adds is ignored; [FORMAT] changes when an older one could no longer make sense of the rest.
 */
public object CopyText {
    private const val FORMAT = 1

    private val json = Json { ignoreUnknownKeys = true }

    public fun of(copy: DeviceCopy): String =
        json.encodeToString(
            CopyDto(FORMAT, copy.sources.map(::SourceDto), copy.profiles.map(::ProfileDto)),
        )

    /** Null when [text] is damaged or of a format this version doesn't know. */
    public fun copy(text: String): DeviceCopy? =
        try {
            json
                .decodeFromString<CopyDto>(text)
                .takeIf { it.format == FORMAT }
                ?.let { dto -> DeviceCopy(dto.sources.map { it.toSource() }, dto.profiles.map { it.toProfile() }) }
        } catch (_: IllegalArgumentException) {
            null
        }
}

@Serializable
private class CopyDto(
    val format: Int,
    val sources: List<SourceDto>,
    val profiles: List<ProfileDto>,
)

/** [account] is a [StoredText]. */
@Serializable
private class SourceDto(
    val id: Long,
    val name: String,
    val account: String,
    val guides: List<String>,
) {
    constructor(source: CopiedSource) :
        this(source.id.value, source.name, StoredText.of(source.account), source.guides)

    fun toSource() =
        CopiedSource(SourceId(id), name, requireNotNull(StoredText.account(account)) { "Unknown login" }, guides)
}

@Serializable
private class ProfileDto(
    val name: String,
    val color: String,
    val pinHash: String?,
    val pinSalt: String?,
    val kids: Boolean,
    val channelView: String,
    val sources: List<Long>,
    val groups: List<GroupDto>,
    val favorites: List<ChannelDto>,
    val recents: List<ChannelDto>,
    val variants: List<VariantDto>,
) {
    constructor(profile: CopiedProfile) : this(
        name = profile.name,
        color = profile.color.name,
        pinHash = profile.pin?.let { Base64.encode(it.hash) },
        pinSalt = profile.pin?.let { Base64.encode(it.salt) },
        kids = profile.kids,
        channelView = profile.channelView.name,
        sources = profile.sources.map { it.value },
        groups = profile.groups.map { GroupDto(it.source.value, it.name) },
        favorites = profile.favorites.map { ChannelDto(it.channel.source.value, it.channel.id, it.position) },
        recents =
            profile.recents.map { ChannelDto(it.channel.source.value, it.channel.id, it.watchedAtEpochMillis) },
        variants = profile.variants.map { VariantDto(it.channel.source.value, it.channel.id, it.stem) },
    )

    fun toProfile(): CopiedProfile {
        val pin = if (pinHash != null && pinSalt != null) HashedPin(pinHash.bytes(), pinSalt.bytes()) else null
        require(pin != null || !kids) { "A kids profile without a PIN" }
        return CopiedProfile(
            name = name,
            color = ProfileColor.entries.firstOrNull { it.name == color } ?: ProfileColor.Lime,
            pin = pin,
            kids = kids,
            channelView = ChannelView.entries.firstOrNull { it.name == channelView } ?: ChannelView.List,
            sources = sources.map(::SourceId).toSet(),
            groups = groups.map { CopiedGroup(SourceId(it.source), it.name) },
            favorites = favorites.map { CopiedFavorite(it.key(), it.value) },
            recents = recents.map { CopiedRecent(it.key(), it.value) },
            variants = variants.map { CopiedVariant(ChannelKey(SourceId(it.source), it.channel), it.stem) },
        )
    }

    private fun String.bytes() = Base64.decode(this)
}

@Serializable
private class GroupDto(
    val source: Long,
    val name: String,
)

/** [value] is a favorite's position, or when a recent one was watched. */
@Serializable
private class ChannelDto(
    val source: Long,
    val channel: Long,
    val value: Long,
) {
    fun key() = ChannelKey(SourceId(source), channel)
}

@Serializable
private class VariantDto(
    val source: Long,
    val channel: Long,
    val stem: String,
)
