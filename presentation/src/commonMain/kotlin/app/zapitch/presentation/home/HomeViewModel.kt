package app.zapitch.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.FixtureWindow
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleDetails
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.FollowStore
import app.zapitch.domain.port.ReminderStore
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.port.UserLibrary
import app.zapitch.domain.port.WatchStore
import app.zapitch.domain.sports.FixtureBoard
import app.zapitch.domain.usecase.GetTitleDetails
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.common.marked
import app.zapitch.presentation.common.minuteTicks
import app.zapitch.presentation.common.runOperation
import app.zapitch.presentation.guide.GuideNow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

public data class HomeUiState(
    val loaded: Boolean = false,
    /** On now, for followed teams and then followed sports. */
    val events: List<Fixture> = emptyList(),
    val unfinished: List<ContinueItem> = emptyList(),
    val recent: List<StationItem> = emptyList(),
    val favorites: List<StationItem> = emptyList(),
    val refresh: Operation = Operation.Idle,
    /** Soonest first, until their programme ends. */
    val reminders: List<Reminder> = emptyList(),
    /** Newest first. */
    val myList: List<Title> = emptyList(),
    /** Movies and shows the provider added lately, newest first, of those downloaded so far. */
    val newest: List<Title> = emptyList(),
) {
    val isEmpty: Boolean
        get() =
            events.isEmpty() && unfinished.isEmpty() && recent.isEmpty() && favorites.isEmpty() &&
                reminders.isEmpty() && myList.isEmpty() && newest.isEmpty()

    /** Nothing read yet, or nothing to show while the channels download: more is coming, not a welcome. */
    val waiting: Boolean
        get() = !loaded || (isEmpty && refresh == Operation.Running)
}

/** More about the title in focus, for the top of the screen. */
public data class HomeLook(
    val key: TitleKey,
    val title: Title? = null,
    val details: TitleDetails? = null,
    val pictureUrl: String? = null,
)

/** What someone most likely came for. */
public class HomeViewModel(
    observeStations: ObserveStations,
    library: UserLibrary,
    fixtures: Flow<List<Fixture>>,
    follows: FollowStore,
    private val board: FixtureBoard,
    private val clock: Clock,
    private val toggleFavorite: ToggleFavorite,
    watch: WatchStore,
    /** Brings old channels up to date as Home opens. Nothing where the app sees to that itself. */
    refreshChannels: suspend () -> Unit,
    guide: GuideNow,
    reminders: ReminderStore,
    private val titles: TitleReader,
    private val getDetails: GetTitleDetails,
) : ViewModel() {
    private data class Looking(
        val key: TitleKey,
        val pictureUrl: String?,
    )

    private val refresh = MutableStateFlow<Operation>(Operation.Idle)

    private val events: Flow<List<Fixture>> =
        // Events take a moment to work out, and the rest shouldn't wait for them.
        combine(fixtures.onStart { emit(emptyList()) }, follows.follows(), minuteTicks(clock), ::eventsFor)

    private val stations: Flow<Pair<List<StationItem>, List<StationItem>>> =
        combine(
            observeStations(ChannelQuery.Recent),
            observeStations(ChannelQuery.Favorites),
            library.favorites(),
            ::stationsFor,
        )

    public val state: StateFlow<HomeUiState> =
        combine(
            events,
            guide.fill(
                guide.fill(stations, { it.first }) { (_, favorites), recent -> recent to favorites },
                { it.second },
            ) { (recent, _), favorites -> recent to favorites },
            combine(
                watch.continueWatching(),
                watch.myList(),
                titles.newest(MAX_CARDS),
            ) { unfinished, kept, newest -> Triple(unfinished, kept.take(MAX_CARDS), newest) },
            refresh,
            combine(reminders.reminders(), minuteTicks(clock)) { all, now -> all.filter { it.endMillis > now } },
        ) { events, (recent, favorites), (unfinished, kept, newest), refresh, reminded ->
            HomeUiState(loaded = true, events, unfinished, recent, favorites, refresh, reminded, kept, newest)
        }.stateIn(
            viewModelScope,
            // An old Home would flash by, and take focus to things about to vanish.
            SharingStarted.WhileSubscribed(KEEP_MILLIS, replayExpirationMillis = 0),
            HomeUiState(),
        )

    private val looking = MutableStateFlow<Looking?>(null)

    /** The title someone stopped on. Its picture comes first when it's known, and what only the provider says after. */
    @OptIn(ExperimentalCoroutinesApi::class)
    public val look: StateFlow<HomeLook?> =
        looking
            .transformLatest { wanted ->
                if (wanted == null) return@transformLatest emit(null)
                // Moving along a row passes many titles, and each one's details are a request to the provider.
                delay(SETTLE_MILLIS)
                val known = HomeLook(wanted.key, titles.find(wanted.key), pictureUrl = wanted.pictureUrl)
                emit(known)
                try {
                    val details = getDetails(wanted.key)
                    emit(known.copy(details = details, pictureUrl = details.backdropUrl ?: wanted.pictureUrl))
                } catch (_: ProviderException) {
                    // The rows say enough without it, and opening the title says what's wrong.
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

    /** [key] is null for what isn't a title. [pictureUrl] is its wide picture, if a row has it. */
    public fun look(
        key: TitleKey?,
        pictureUrl: String? = null,
    ) {
        looking.value = key?.let { Looking(it, pictureUrl) }
    }

    init {
        viewModelScope.launch { runOperation({ refresh.value = it }, refreshChannels) }
    }

    public fun toggle(station: Station) {
        viewModelScope.launch { toggleFavorite(station) }
    }

    private fun eventsFor(
        fixtures: List<Fixture>,
        follows: Follows,
        now: Long,
    ): List<Fixture> {
        val live =
            fixtures.filter { board.isForYou(it, follows) && board.window(it, now) == FixtureWindow.LiveNow }
        return board.arrange(live, follows).take(MAX_CARDS)
    }

    private fun stationsFor(
        recent: List<Station>,
        favorites: List<Station>,
        favoriteKeys: Set<ChannelKey>,
    ) = recent.take(MAX_CARDS).marked(favoriteKeys) to favorites.take(MAX_CARDS).marked(favoriteKeys)

    private companion object {
        const val MAX_CARDS = 20
        const val KEEP_MILLIS = 5_000L
        const val SETTLE_MILLIS = 400L
    }
}
