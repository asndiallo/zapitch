package app.zapitch.core

import app.zapitch.data.sql.ProfileText
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.CopiedFavorite
import app.zapitch.domain.model.CopiedGroup
import app.zapitch.domain.model.CopiedListed
import app.zapitch.domain.model.CopiedPreferences
import app.zapitch.domain.model.CopiedProfile
import app.zapitch.domain.model.CopiedRecent
import app.zapitch.domain.model.CopiedSource
import app.zapitch.domain.model.CopiedVariant
import app.zapitch.domain.model.CopiedWatch
import app.zapitch.domain.model.DeviceCopy
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.HashedPin
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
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
            CopyDto(
                FORMAT,
                copy.sources.map(::SourceDto),
                copy.profiles.map(::ProfileDto),
                copy.preferences?.let { PreferencesDto(it) },
                copy.leftOut,
            ),
        )

    /** One profile on its own, for this device: its sources are by the device's numbers. */
    public object OfProfile : ProfileText {
        override fun write(profile: CopiedProfile): String = json.encodeToString(ProfileDto(profile))

        override fun read(text: String): CopiedProfile? =
            try {
                json.decodeFromString<ProfileDto>(text).toProfile()
            } catch (_: IllegalArgumentException) {
                null
            }
    }

    /** Null when [text] is damaged or of a format this version doesn't know. */
    public fun copy(text: String): DeviceCopy? =
        try {
            json
                .decodeFromString<CopyDto>(text)
                .takeIf { it.format == FORMAT }
                ?.let { dto ->
                    DeviceCopy(
                        dto.sources.map { it.toSource() },
                        dto.profiles.map { it.toProfile() },
                        dto.preferences?.toPreferences(),
                        dto.leftOut,
                    )
                }
        } catch (_: IllegalArgumentException) {
            null
        }
}

@Serializable
private class CopyDto(
    val format: Int,
    val sources: List<SourceDto>,
    val profiles: List<ProfileDto>,
    val preferences: PreferencesDto? = null,
    val leftOut: List<String> = emptyList(),
)

@Serializable
internal class PreferencesDto(
    val groupQualities: Boolean,
    val autoplayNext: Boolean,
) {
    constructor(preferences: CopiedPreferences) : this(preferences.groupQualities, preferences.autoplayNext)

    fun toPreferences() = CopiedPreferences(groupQualities, autoplayNext)
}

/** [account] is a [StoredText]. */
@Serializable
private class SourceDto(
    val id: Long,
    val name: String,
    val account: String,
    val guides: List<String>,
    // Not in a copy from a version before it, like the others with a default.
    val shared: String? = null,
) {
    constructor(source: CopiedSource) :
        this(source.id.value, source.name, StoredText.of(source.account), source.guides, source.shared?.value)

    fun toSource() =
        CopiedSource(
            SourceId(id),
            name,
            requireNotNull(StoredText.account(account)) {
                "Unknown login"
            },
            guides,
            shared?.let(::SharedId),
        )
}

@Serializable
internal class ProfileDto(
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
    // Not in a copy from a version before these.
    val myList: List<ListedDto> = emptyList(),
    val myListOrder: String = MyListOrder.Added.name,
    val watched: List<WatchDto> = emptyList(),
    val teams: List<String> = emptyList(),
    val sports: List<String> = emptyList(),
    val reminders: List<ReminderDto> = emptyList(),
    val id: String? = null,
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
        myList = profile.myList.map { ListedDto(TitleDto(it.title), it.addedAtEpochMillis) },
        myListOrder = profile.myListOrder.name,
        watched = profile.watched.map(::WatchDto),
        teams = profile.follows.teams.toList(),
        sports = profile.follows.sports.map { it.name },
        reminders = profile.reminders.map(::ReminderDto),
        id = profile.id?.value,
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
            myList = myList.mapNotNull { item -> item.title.toTitle()?.let { CopiedListed(it, item.addedAt) } },
            myListOrder = MyListOrder.entries.firstOrNull { it.name == myListOrder } ?: MyListOrder.Added,
            watched = watched.mapNotNull { it.toWatch() },
            follows = Follows(teams.toSet(), Sport.entries.filter { it.name in sports }.toSet()),
            reminders = reminders.map { it.toReminder() },
            id = id?.let(::SharedId),
        )
    }

    private fun String.bytes() = Base64.decode(this)
}

@Serializable
internal class GroupDto(
    val source: Long,
    val name: String,
)

/** [value] is a favorite's position, or when a recent one was watched. */
@Serializable
internal class ChannelDto(
    val source: Long,
    val channel: Long,
    val value: Long,
) {
    fun key() = ChannelKey(SourceId(source), channel)
}

@Serializable
internal class VariantDto(
    val source: Long,
    val channel: Long,
    val stem: String,
)

@Serializable
internal class TitleDto(
    val source: Long,
    val kind: String,
    val id: Long,
    val name: String,
    val poster: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    val quality: String = "",
    val extension: String = "",
) {
    constructor(title: Title) : this(
        title.key.source.value,
        title.key.kind.name,
        title.key.id,
        title.name,
        title.posterUrl,
        title.year,
        title.rating,
        title.quality,
        title.extension,
    )

    /** Null for a kind this version doesn't know. */
    fun toTitle(): Title? {
        val kind = TitleKind.entries.firstOrNull { it.name == kind } ?: return null
        return Title(TitleKey(SourceId(source), kind, id), name, poster, year, rating, quality, extension)
    }
}

@Serializable
internal class ListedDto(
    val title: TitleDto,
    val addedAt: Long,
)

@Serializable
internal class WatchDto(
    val title: TitleDto,
    val episode: Long? = null,
    val season: Int? = null,
    val number: Int? = null,
    val position: Long,
    val duration: Long,
    val watchedAt: Long,
) {
    constructor(watch: CopiedWatch) : this(
        TitleDto(watch.title),
        watch.episode,
        watch.season,
        watch.number,
        watch.progress.positionMillis,
        watch.progress.durationMillis,
        watch.watchedAtEpochMillis,
    )

    fun toWatch(): CopiedWatch? =
        title.toTitle()?.let { CopiedWatch(it, episode, season, number, Progress(position, duration), watchedAt) }
}

@Serializable
internal class ReminderDto(
    val source: Long,
    val channel: Long,
    val channelName: String,
    val title: String,
    val start: Long,
    val end: Long,
) {
    constructor(reminder: Reminder) : this(
        reminder.channel.source.value,
        reminder.channel.id,
        reminder.channelName,
        reminder.title,
        reminder.startMillis,
        reminder.endMillis,
    )

    fun toReminder() = Reminder(ChannelKey(SourceId(source), channel), channelName, title, start, end)
}
