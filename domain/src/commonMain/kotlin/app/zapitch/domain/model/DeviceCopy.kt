package app.zapitch.domain.model

/**
 * What another device needs to start where this one is: the sources and the profiles. Channels and guides aren't in
 * it, since each device downloads its own.
 */
public data class DeviceCopy(
    val sources: List<CopiedSource>,
    val profiles: List<CopiedProfile>,
    /** Null from a version before it was copied. */
    val preferences: CopiedPreferences? = null,
    /** The names of the sources that aren't in it, since their logins couldn't be read. */
    val leftOut: List<String> = emptyList(),
) {
    /** Whether all that [profile] uses is here. Replacing one with less would lose its favorites. */
    public fun isWhole(profile: CopiedProfile): Boolean = sources.map { it.id }.containsAll(profile.sources)
}

/** The settings that are someone's taste. The others suit one device's screen, storage or network. */
public data class CopiedPreferences(
    val groupQualities: Boolean,
    val autoplayNext: Boolean,
)

/** [id] is the sending device's, and only ties profiles to their sources: each device numbers its own. */
public data class CopiedSource(
    val id: SourceId,
    val name: String,
    val account: ProviderAccount,
    val guides: List<String>,
    /** Null from a version before sources had one. */
    val shared: SharedId? = null,
) {
    /** A guide's address can carry a personal key. */
    override fun toString(): String = "CopiedSource(redacted)"
}

public data class CopiedProfile(
    val name: String,
    val color: ProfileColor,
    /** A kids profile always has one. */
    val pin: HashedPin?,
    val kids: Boolean,
    val channelView: ChannelView,
    val sources: Set<SourceId>,
    val groups: List<CopiedGroup>,
    val favorites: List<CopiedFavorite>,
    val recents: List<CopiedRecent>,
    val variants: List<CopiedVariant>,
    val myList: List<CopiedListed> = emptyList(),
    val myListOrder: MyListOrder = MyListOrder.Added,
    val watched: List<CopiedWatch> = emptyList(),
    val follows: Follows = Follows(),
    val reminders: List<Reminder> = emptyList(),
    /** Null from a version before profiles had one. */
    val id: SharedId? = null,
)

/** A country or theme the profile watches. */
public data class CopiedGroup(
    val source: SourceId,
    val name: String,
)

public data class CopiedFavorite(
    val channel: ChannelKey,
    val position: Long,
)

public data class CopiedRecent(
    val channel: ChannelKey,
    val watchedAtEpochMillis: Long,
)

/** The whole title, since the other device may never have loaded its category, and opens it by what it stored. */
public data class CopiedListed(
    val title: Title,
    val addedAtEpochMillis: Long,
)

/** How far a movie or an episode was watched. */
public data class CopiedWatch(
    val title: Title,
    /** Null for a movie. */
    val episode: Long?,
    val season: Int?,
    val number: Int?,
    val progress: Progress,
    val watchedAtEpochMillis: Long,
)

/** The quality chosen by hand for the station called [stem]. */
public data class CopiedVariant(
    val channel: ChannelKey,
    val stem: String,
)
