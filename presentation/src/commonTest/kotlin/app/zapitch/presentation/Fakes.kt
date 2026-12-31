package app.zapitch.presentation

import app.zapitch.domain.catalog.Topic
import app.zapitch.domain.model.CatalogCategory
import app.zapitch.domain.model.CatalogChannel
import app.zapitch.domain.model.CatalogTitle
import app.zapitch.domain.model.Category
import app.zapitch.domain.model.CategoryGroup
import app.zapitch.domain.model.CategoryKey
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.GuideKey
import app.zapitch.domain.model.HashedPin
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.PinTries
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.PlaybackSettings
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.Programme
import app.zapitch.domain.model.ProgrammeMatch
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.Season
import app.zapitch.domain.model.Source
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.StreamLocation
import app.zapitch.domain.model.StreamSpec
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategory
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.model.Variant
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.CatalogReader
import app.zapitch.domain.port.CatalogSource
import app.zapitch.domain.port.CatalogWriter
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.FollowStore
import app.zapitch.domain.port.GroupSelection
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.GuideReader
import app.zapitch.domain.port.OnDemandSource
import app.zapitch.domain.port.PinHasher
import app.zapitch.domain.port.PinStore
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.ProfileStore
import app.zapitch.domain.port.ReminderStore
import app.zapitch.domain.port.SavedTitleDetails
import app.zapitch.domain.port.SimilarTitles
import app.zapitch.domain.port.SourceStore
import app.zapitch.domain.port.TitleDetailsStore
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.port.TitleWriter
import app.zapitch.domain.port.TopicSearch
import app.zapitch.domain.port.UserLibrary
import app.zapitch.domain.port.WatchStore
import app.zapitch.domain.usecase.AddSource
import app.zapitch.domain.usecase.ChangePin
import app.zapitch.domain.usecase.CheckPin
import app.zapitch.domain.usecase.FindByTopic
import app.zapitch.domain.usecase.FindSimilarTitles
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.RecoverPin
import app.zapitch.domain.usecase.RefreshSource
import app.zapitch.domain.usecase.RefreshSources
import app.zapitch.domain.usecase.RemoveSource
import app.zapitch.domain.usecase.SuggestTitles
import app.zapitch.presentation.guide.GuideNow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlin.time.Duration

internal val testAccount = ProviderAccount.Xtream("http://tv.example", "user", "s3cret")
internal val testSource = SourceId(1)
internal val testCategory = CategoryKey(testSource, "10")

internal fun testKey(id: Long) = ChannelKey(testSource, id)

internal fun testChannel(id: Long) = Channel(testKey(id), "Channel $id", null, null, 0, StreamSpec("$id"))

/** One station in several qualities, best first. */
internal fun testStation(
    name: String,
    vararg ids: Long,
) = ids.mapIndexed { index, id ->
    testChannel(id).copy(name = "$name ${QUALITIES[index]}", variant = Variant("US/$name", QUALITIES[index], 9 - index))
}

private val QUALITIES = listOf("4K", "FHD", "HD", "SD")

/** An in-memory app: every store, wired to real use cases. */
internal class FakeWorld(
    initialChannels: List<Channel> = emptyList(),
) {
    var now = 1_000_000_000L
    val provider = FakeProvider()
    val sources = FakeSources()
    val profiles = FakeProfiles()
    val vault = FakeVault()
    val catalog = FakeCatalog(initialChannels, sources)
    val clock = Clock { now }
    val guide = FakeGuide()
    val guideNow = GuideNow(guide, clock)
    val reminders = FakeReminders()
    val settings = FakeSettings()
    val observeStations = ObserveStations(catalog, catalog, settings)

    // The test's own dispatcher, so waiting for the test to settle waits for refreshes too.
    val refresh = RefreshSource(provider, catalog, vault, clock, computeDispatcher = Dispatchers.Main)
    val refreshSources = RefreshSources(sources, refresh, clock)
    val addSource = AddSource(provider, sources, profiles, vault, refresh)
    val guideAddresses = FakeGuideAddresses()
    val removeSource = RemoveSource(sources, vault, guideAddresses)
    val pins = FakePins(profiles)
    val changePin = ChangePin(pins, ReversingHasher)
    val checkPin = CheckPin(pins, ReversingHasher, clock)
    val recoverPin = RecoverPin(vault, pins)
}

internal class FakeProvider : CatalogSource {
    var failure: Exception? = null
    var authentications = 0
    var loads = 0
    val loadedWith = mutableListOf<ProviderAccount>()

    /** How long a list takes to download. */
    var loading: Duration = Duration.ZERO

    override suspend fun authenticate(account: ProviderAccount): ProviderAccount {
        authentications++
        failure?.let { throw it }
        return account
    }

    override suspend fun relocate(
        account: ProviderAccount,
        address: String,
    ): ProviderAccount {
        failure?.let { throw it }
        return (account as ProviderAccount.Xtream).copy(baseUrl = address)
    }

    override suspend fun load(
        account: ProviderAccount,
        onBatch: (List<CatalogChannel>) -> Unit,
    ): List<CatalogCategory> {
        loads++
        loadedWith += account
        delay(loading)
        failure?.let { throw it }
        onBatch((1L..3L).map { CatalogChannel(it, listOf("10"), "Channel $it", stream = StreamSpec("$it")) })
        return listOf(CatalogCategory("10", "US| SPORTS", "US"))
    }
}

internal class FakeSources : SourceStore {
    val all = MutableStateFlow(emptyList<Source>())
    private var nextId = 1L

    override fun sources(): Flow<List<Source>> = all

    override suspend fun create(name: String): SourceId {
        val id = SourceId(nextId++)
        all.update { it + Source(id, name, 0) }
        return id
    }

    override suspend fun rename(
        source: SourceId,
        name: String,
    ) = all.update { list -> list.map { if (it.id == source) it.copy(name = name) else it } }

    override suspend fun remove(source: SourceId) = all.update { list -> list.filter { it.id != source } }
}

internal class FakeProfiles : ProfileStore {
    val all = MutableStateFlow(emptyList<Profile>())
    private var nextId = 1L

    override fun profiles(): Flow<List<Profile>> = all

    override suspend fun create(
        name: String,
        color: ProfileColor,
        sources: Set<SourceId>,
    ): ProfileId {
        val id = ProfileId(nextId++)
        all.update { it + Profile(id, name, color, sources) }
        return id
    }

    /** Like the real store, keeps the lock, which only [FakePins] changes. */
    override suspend fun update(profile: Profile) =
        all.update { list ->
            list.map { if (it.id == profile.id) profile.copy(hasPin = it.hasPin, kids = it.kids) else it }
        }

    override suspend fun remove(profile: ProfileId) = all.update { list -> list.filter { it.id != profile } }
}

/** Keeps PINs as the digits reversed: the rules don't depend on the hash. */
internal object ReversingHasher : PinHasher {
    override fun newSalt() = byteArrayOf(1)

    override fun hash(
        pin: String,
        salt: ByteArray,
    ) = pin.reversed().encodeToByteArray()
}

/** Shares the profiles' flags, as the database keeps both in one row. */
internal class FakePins(
    private val profiles: FakeProfiles,
) : PinStore {
    private val pins = mutableMapOf<ProfileId, HashedPin>()
    private val tries = mutableMapOf<ProfileId, PinTries>()

    override suspend fun pin(profile: ProfileId) = pins[profile]

    override suspend fun setLock(
        profile: ProfileId,
        pin: HashedPin?,
        kids: Boolean,
    ) {
        if (pin == null) pins -= profile else pins[profile] = pin
        tries -= profile
        profiles.all.update { list ->
            list.map { if (it.id == profile) it.copy(hasPin = pin != null, kids = kids) else it }
        }
    }

    override suspend fun tries(profile: ProfileId) = tries[profile] ?: PinTries()

    override suspend fun setTries(
        profile: ProfileId,
        tries: PinTries,
    ) {
        this.tries[profile] = tries
    }
}

internal class FakeGuideAddresses : GuideAddresses {
    val saved = mutableMapOf<SourceId, List<String>>()

    override suspend fun of(source: SourceId): List<String> = saved[source].orEmpty()

    override suspend fun save(
        source: SourceId,
        addresses: List<String>,
    ) {
        saved[source] = addresses
    }

    override suspend fun remove(source: SourceId) {
        saved.remove(source)
    }
}

internal class FakeReminders : ReminderStore {
    val all = MutableStateFlow(emptyList<Reminder>())

    override fun reminders(): Flow<List<Reminder>> = all

    override suspend fun add(reminder: Reminder) {
        all.value = (all.value.filterNot { it.sameAs(reminder) } + reminder).sortedBy { it.startMillis }
    }

    override suspend fun remove(reminder: Reminder) {
        all.value = all.value.filterNot { it.sameAs(reminder) }
    }

    override suspend fun removeEnded(atMillis: Long) {
        all.value = all.value.filter { it.endMillis > atMillis }
    }
}

internal class FakeVault : AccountVault {
    val accounts = mutableMapOf<SourceId, ProviderAccount>()

    override suspend fun load(source: SourceId) = accounts[source]

    override suspend fun save(
        source: SourceId,
        account: ProviderAccount,
    ) {
        accounts[source] = account
    }

    override suspend fun remove(source: SourceId) {
        accounts -= source
    }
}

internal class FakeCatalog(
    initial: List<Channel>,
    private val sources: FakeSources,
) : CatalogReader,
    CatalogWriter,
    UserLibrary {
    private val channels = MutableStateFlow(initial)
    val categories =
        MutableStateFlow(if (initial.isEmpty()) emptyList() else listOf(Category(testCategory, "US| NEWS", "US")))

    // A list, since order numbers them: a set with the same keys in another order would count as unchanged.
    private val favorites = MutableStateFlow(emptyList<ChannelKey>())
    val chosen = MutableStateFlow(emptySet<ChannelKey>())
    private val recent = MutableStateFlow(emptyList<Long>())
    val watched: List<Long> get() = recent.value
    val searches = mutableListOf<String>()

    /** How long a category's channels take to read, as a large one does from the database. */
    var readingCategory: Duration = Duration.ZERO

    override fun visibleCategories(): Flow<List<Category>> = categories

    override fun channels(query: ChannelQuery): Flow<List<Channel>> {
        if (query is ChannelQuery.Search) searches += query.text
        val wait = if (query is ChannelQuery.InCategory) readingCategory else Duration.ZERO
        return combine(channels, favorites, recent) { all, favorite, _ ->
            // Newest first, as the database lists them.
            if (query == ChannelQuery.Recent) {
                return@combine watched.asReversed().distinct().mapNotNull { id -> all.firstOrNull { it.key.id == id } }
            }
            all.filter {
                when (query) {
                    is ChannelQuery.InCategory -> query.category == testCategory

                    is ChannelQuery.Search -> query.text in it.name

                    is ChannelQuery.Exactly -> it.key in query.channels

                    is ChannelQuery.WithGuide -> it.guideId != null && query.group == "US"

                    ChannelQuery.Favorites -> return@combine favorite.mapNotNull { key ->
                        all.firstOrNull {
                            it.key ==
                                key
                        }
                    }

                    ChannelQuery.Recent -> it.key.id in watched
                }
            }
        }.onStart { delay(wait) }
    }

    override suspend fun variantsOf(channels: List<Channel>): List<Channel> {
        val stems = channels.mapNotNull { it.variant?.stem }.toSet()
        return this.channels.value.filter { it.variant?.stem in stems }
    }

    override fun chosenVariants(): Flow<Set<ChannelKey>> = chosen

    override suspend fun chooseVariant(channel: Channel) = chosen.update { it + channel.key }

    override suspend fun replace(
        source: SourceId,
        categories: List<CatalogCategory>,
        channels: List<CatalogChannel>,
        atEpochMillis: Long,
    ) {
        this.categories.value = categories.map { Category(CategoryKey(source, it.id), it.name, it.group) }
        this.channels.value = channels.map { testChannel(it.id).copy(key = ChannelKey(source, it.id)) }
        sources.all.update { list ->
            list.map { if (it.id == source) it.copy(refreshedAtEpochMillis = atEpochMillis) else it }
        }
    }

    override fun favorites(): Flow<Set<ChannelKey>> = favorites.map { it.toSet() }

    override suspend fun setFavorite(
        channel: ChannelKey,
        favorite: Boolean,
    ) = favorites.update {
        if (!favorite) {
            it - channel
        } else if (channel in it) {
            it
        } else {
            it + channel
        }
    }

    override suspend fun orderFavorites(stations: List<Set<ChannelKey>>) =
        favorites.update { now -> (stations.flatten().filter { it in now } + now).distinct() }

    override suspend fun markWatched(
        channel: ChannelKey,
        atEpochMillis: Long,
    ) {
        recent.update { it + channel.id }
    }

    override suspend fun forgetWatched(channels: Set<ChannelKey>) =
        recent.update { all -> all - channels.map { it.id }.toSet() }

    override suspend fun forgetEverythingWatched() = recent.update { emptyList() }

    private val view = MutableStateFlow(ChannelView.List)

    override fun channelView(): Flow<ChannelView> = view

    override suspend fun setChannelView(view: ChannelView) {
        this.view.value = view
    }
}

internal class FakeSettings : PlaybackSettingsStore {
    override val settings = MutableStateFlow(PlaybackSettings())

    override fun update(settings: PlaybackSettings) {
        this.settings.value = settings
    }
}

internal class FakeGroups : GroupSelection {
    private val all =
        MutableStateFlow(listOf("US", "UK").map { CategoryGroup(testSource, it, 1, selected = false) })

    override fun groups(): Flow<List<CategoryGroup>> = all

    override suspend fun setSelected(
        group: CategoryGroup,
        selected: Boolean,
    ) = all.update { list -> list.map { if (it.name == group.name) it.copy(selected = selected) else it } }

    override suspend fun clearSelection() = all.update { list -> list.map { it.copy(selected = false) } }
}

internal class FakeFollows : FollowStore {
    val state = MutableStateFlow(Follows())

    override fun follows(): Flow<Follows> = state

    override suspend fun setTeam(
        team: String,
        followed: Boolean,
    ) = state.update { it.copy(teams = if (followed) it.teams + team else it.teams - team) }

    override suspend fun setSport(
        sport: Sport,
        followed: Boolean,
    ) = state.update { it.copy(sports = if (followed) it.sports + sport else it.sports - sport) }
}

internal fun testTitle(
    id: Long,
    kind: TitleKind = TitleKind.Movie,
) = Title(TitleKey(testSource, kind, id), "Title $id", extension = "mkv")

/** Two seasons of two episodes, numbered 11, 12, 21 and 22. */
internal val testSeasons =
    listOf(1, 2).map { season ->
        Season(season, listOf(1, 2).map { Episode(season * 10L + it, season, it, "E$it", "mp4") })
    }

/** Movies and shows, from the provider to the profile. */
internal class FakeTitles :
    TitleReader,
    SimilarTitles,
    TopicSearch,
    TitleWriter,
    TitleDetailsStore,
    WatchStore,
    OnDemandSource {
    val categories = MutableStateFlow(emptyList<TitleCategory>())
    val titles = MutableStateFlow(emptyMap<String, List<Title>>())
    val complete = MutableStateFlow(false)
    val loadedAt = mutableMapOf<String?, Long>()
    val requested = mutableListOf<String>()
    var failure: ProviderException? = null
    var details = TitleDetails("Plot")

    /** The provider's categories, and their groups. */
    var provided = listOf("A" to "EN", "B" to "EN", "C" to "FR")

    /** How long the provider takes to list a category. */
    var listing: Duration = Duration.ZERO

    /** How long the provider takes to give [details]. */
    var answering: Duration = Duration.ZERO
    val watched = MutableStateFlow(emptyList<ContinueItem>())
    val kept = MutableStateFlow(emptyList<Title>())
    val newest = MutableStateFlow(emptyList<Title>())
    val datedAfter = mutableListOf<Long>()

    override fun newest(max: Int): Flow<List<Title>> = newest.map { it.take(max) }

    /** What was added lately, by group. */
    val newestIn = mutableMapOf<String, List<Title>>()

    override suspend fun newestIn(
        kind: TitleKind,
        group: String,
        max: Int,
    ): List<Title> = newestIn[group].orEmpty().take(max)

    override suspend fun first(
        category: TitleCategoryKey,
        max: Int,
    ): List<Title> = titles.value[category.id].orEmpty().take(max)

    override fun categories(kind: TitleKind): Flow<List<TitleCategory>> = categories

    override fun titles(category: TitleCategoryKey): Flow<List<Title>> = titles.map { it[category.id].orEmpty() }

    override fun search(
        text: String,
        kinds: Set<TitleKind>,
    ): Flow<List<Title>> = titles.map { all -> all.values.flatten().filter { text in it.name && it.key.kind in kinds } }

    override fun search(
        text: String,
        category: TitleCategoryKey,
    ): Flow<List<Title>> =
        titles(category).map { all ->
            all.filter { title -> text.split(" ").all { title.name.contains(it, ignoreCase = true) } }
        }

    override suspend fun find(key: TitleKey): Title? =
        titles.value.values
            .flatten()
            .firstOrNull { it.key == key }

    override fun isComplete(kind: TitleKind): Flow<Boolean> = complete

    /** Genres given by details, and what's found like a title once it has one. */
    val genres = mutableMapOf<TitleKey, String>()
    var sameThemes = emptyList<Title>()
    var sameSeries = emptyList<Title>()
    var sameCategory = emptyList<Title>()
    var group: String? = "EN"
    val findSimilar = FindSimilarTitles(this, this)

    /** What any genre or category finds. */
    var ofTopic = emptyList<Title>()
    val findByTopic = FindByTopic(this, this)

    override suspend fun find(
        topic: Topic,
        kinds: Set<TitleKind>,
        category: TitleCategoryKey?,
        max: Int,
    ): List<Title> = ofTopic.take(max)

    val suggest = SuggestTitles(this, this, this, findSimilar, Dispatchers.Unconfined)

    override suspend fun groupOf(key: TitleKey): String? = group

    override suspend fun sameSeries(title: Title): List<Title> = sameSeries

    override suspend fun sameThemes(
        key: TitleKey,
        max: Int,
    ): List<Title> = if (key in genres) sameThemes.take(max) else emptyList()

    override suspend fun sameCategory(
        key: TitleKey,
        max: Int,
    ): List<Title> = sameCategory.take(max)

    override suspend fun setGenre(
        key: TitleKey,
        genre: String,
    ) {
        genres[key] = genre
    }

    val savedDetails = mutableMapOf<TitleKey, SavedTitleDetails>()

    override suspend fun saved(key: TitleKey): SavedTitleDetails? = savedDetails[key]

    override suspend fun save(
        key: TitleKey,
        details: TitleDetails,
        atEpochMillis: Long,
    ) {
        savedDetails[key] = SavedTitleDetails(details, atEpochMillis)
    }

    val pictures = mutableMapOf<TitleKey, String>()

    override suspend fun setPicture(
        key: TitleKey,
        url: String,
    ) {
        pictures[key] = url
    }

    override suspend fun loadedAt(
        source: SourceId,
        kind: TitleKind,
        categoryId: String?,
    ) = loadedAt[categoryId] ?: 0

    override suspend fun replaceCategories(
        source: SourceId,
        kind: TitleKind,
        categories: List<CatalogCategory>,
        atEpochMillis: Long,
    ) {
        this.categories.value =
            categories.map { TitleCategory(TitleCategoryKey(source, kind, it.id), it.name, it.group) }
        loadedAt[null] = atEpochMillis
    }

    override suspend fun replaceTitles(
        category: TitleCategoryKey,
        titles: List<CatalogTitle>,
        atEpochMillis: Long,
        datedAfterMillis: Long,
    ) {
        datedAfter += datedAfterMillis
        this.titles.update { all -> all + (category.id to titles.map { testTitle(it.id, category.kind) }) }
        loadedAt[category.id] = atEpochMillis
    }

    override fun addTitles(
        source: SourceId,
        kind: TitleKind,
        titles: List<CatalogTitle>,
        datedAfterMillis: Long,
    ) = this.titles.update { all -> all + ("$kind" to titles.map { testTitle(it.id, kind) }) }

    override suspend fun markComplete(
        source: SourceId,
        kind: TitleKind,
        atEpochMillis: Long,
    ) {
        complete.value = true
    }

    override suspend fun titleCategories(
        account: ProviderAccount,
        kind: TitleKind,
    ): List<CatalogCategory> {
        requested += "categories"
        failure?.let { throw it }
        return provided.map { (id, group) -> CatalogCategory(id, id, group) }
    }

    override suspend fun titles(
        account: ProviderAccount,
        kind: TitleKind,
        categoryId: String?,
        onBatch: (List<CatalogTitle>) -> Unit,
    ) {
        requested += categoryId ?: "everything"
        delay(listing)
        failure?.let { throw it }
        onBatch(listOf(CatalogTitle(1, listOfNotNull(categoryId), "x")))
    }

    override suspend fun details(
        account: ProviderAccount,
        kind: TitleKind,
        id: Long,
    ): TitleDetails {
        requested += "details"
        delay(answering)
        failure?.let { throw it }
        return details
    }

    override suspend fun locate(
        account: ProviderAccount,
        kind: TitleKind,
        id: Long,
        extension: String,
    ) = StreamLocation("$kind/$id.$extension")

    override fun continueWatching(): Flow<List<ContinueItem>> = watched

    override fun history(): Flow<List<ContinueItem>> = watched

    override suspend fun forget(title: TitleKey) = watched.update { all -> all.filter { it.playable.title != title } }

    override suspend fun forgetEverything() = watched.update { emptyList() }

    override fun progressOf(title: TitleKey): Flow<Map<Long?, Progress>> =
        watched.map { all ->
            all.filter { it.playable.title == title }.associate { it.playable.episode to it.progress }
        }

    override suspend fun progress(playable: PlayableKey) =
        watched.value.firstOrNull { it.playable == playable }?.progress

    override suspend fun record(
        item: ContinueItem,
        atEpochMillis: Long,
    ) = watched.update { all -> listOf(item) + all.filter { it.playable != item.playable } }

    val order = MutableStateFlow(MyListOrder.Added)

    /** Kept in the order added; the database sorts, so this only filters and sorts by name. */
    override fun myList(
        kind: TitleKind?,
        order: MyListOrder,
    ): Flow<List<Title>> =
        kept.map { titles ->
            val shown = titles.filter { kind == null || it.key.kind == kind }
            if (order == MyListOrder.Name) shown.sortedBy { it.name } else shown
        }

    override fun myListOrder(): Flow<MyListOrder> = order

    override suspend fun setMyListOrder(order: MyListOrder) {
        this.order.value = order
    }

    override suspend fun setInMyList(
        title: Title,
        kept: Boolean,
        atEpochMillis: Long,
    ) = this.kept.update { if (kept) it + title else it - title }
}

/** Programmes by guide id, all of one source. */
internal class FakeGuide : GuideReader {
    val programmes = MutableStateFlow(emptyMap<String, List<Programme>>())
    val requested = mutableListOf<Set<GuideKey>>()

    /** What a title search finds, in the order the database would give. */
    val matches = MutableStateFlow(emptyList<ProgrammeMatch>())

    override fun changes(): Flow<Unit> = programmes.map {}

    override suspend fun search(
        text: String,
        fromMillis: Long,
        limit: Int,
    ): List<ProgrammeMatch> =
        matches.value
            .filter { text.isNotBlank() && text.lowercase() in it.programme.title.lowercase() }
            .filter { it.programme.endMillis > fromMillis }
            .take(limit)

    override suspend fun programmes(
        channels: Set<GuideKey>,
        fromMillis: Long,
        toMillis: Long,
    ): Map<GuideKey, List<Programme>> {
        requested += channels
        return channels
            .associateWith { key ->
                programmes.value[key.id].orEmpty().filter { it.endMillis > fromMillis && it.startMillis < toMillis }
            }.filterValues { it.isNotEmpty() }
    }

    override suspend fun groups(
        fromMillis: Long,
        toMillis: Long,
    ): List<String> = if (covered(fromMillis, toMillis).isEmpty()) emptyList() else listOf("US")

    override suspend fun covered(
        fromMillis: Long,
        toMillis: Long,
    ): Set<GuideKey> =
        programmes.value.keys
            .map { GuideKey(testSource, it) }
            .toSet()
}
