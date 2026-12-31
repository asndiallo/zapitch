package app.zapitch.presentation.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.catalog.TypedWords
import app.zapitch.domain.model.Channel
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.MyListOrder
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.UserLibrary
import app.zapitch.domain.port.WatchStore
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.common.marked
import app.zapitch.presentation.guide.GuideNow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public enum class LibraryShelf { Favorites, MyList, History }

public data class LibraryUiState(
    val loaded: Boolean = false,
    val shelf: LibraryShelf = LibraryShelf.Favorites,
    val stations: List<StationItem> = emptyList(),
    val titles: List<Title> = emptyList(),
    val watched: List<ContinueItem> = emptyList(),
    /** My list shows only this kind, or both when null. */
    val kind: TitleKind? = null,
    val order: MyListOrder = MyListOrder.Added,
    /** Only what has this in its name, or nearly, is shown. */
    val text: String = "",
) {
    val isEmpty: Boolean get() = stations.isEmpty() && titles.isEmpty() && watched.isEmpty()
}

public class LibraryViewModel(
    private val observeStations: ObserveStations,
    private val library: UserLibrary,
    private val watch: WatchStore,
    private val toggleFavorite: ToggleFavorite,
    guide: GuideNow,
) : ViewModel() {
    private val shelf = MutableStateFlow(LibraryShelf.Favorites)
    private val kind = MutableStateFlow<TitleKind?>(null)
    private val text = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    public val state: StateFlow<LibraryUiState> =
        guide
            .fill(
                combine(shelf.flatMapLatest(::content), text) { state, text -> state.matching(text.trim()) },
                { it.stations },
            ) { state, stations -> state.copy(stations = stations) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), LibraryUiState())

    private fun content(shelf: LibraryShelf): Flow<LibraryUiState> =
        when (shelf) {
            LibraryShelf.Favorites -> numbered(channels(shelf, ChannelQuery.Favorites))
            LibraryShelf.History -> history()
            LibraryShelf.MyList -> myList()
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun myList() =
        combine(kind, watch.myListOrder()) { kind, order -> kind to order }.flatMapLatest { (kind, order) ->
            watch.myList(kind, order).map { titles ->
                LibraryUiState(loaded = true, LibraryShelf.MyList, titles = titles, kind = kind, order = order)
            }
        }

    /** On the shelf that's open, and on those opened after it. */
    public fun search(query: String) {
        text.value = query
    }

    /**
     * What has [text] in its name, whatever its accents, marks and spaces, or when nothing has, what's a mistake or two
     * away. In the order it had, and favorites keep the number they have among all of them.
     */
    private fun LibraryUiState.matching(text: String): LibraryUiState {
        if (text.isEmpty()) return this
        val words = TypedWords.of(text)

        fun mistakes(name: String) = if (name.contains(text, ignoreCase = true)) 0 else words?.mistakesIn(name)
        val found = only(text) { mistakes(it) == 0 }
        return if (found.isEmpty) only(text) { mistakes(it) != null } else found
    }

    private fun LibraryUiState.only(
        text: String,
        named: (String) -> Boolean,
    ) = copy(
        stations = stations.filter { named(it.station.name) },
        titles = titles.filter { named(it.name) },
        watched = watched.filter { named(it.name) },
        text = text,
    )

    /** Only movies, only shows, or both when null. */
    public fun showOnly(kind: TitleKind?) {
        this.kind.value = kind
    }

    /** The next of the orders, after the last the first; kept for the profile. */
    public fun nextOrder() {
        val orders = MyListOrder.entries
        val next = orders[(orders.indexOf(state.value.order) + 1) % orders.size]
        viewModelScope.launch { watch.setMyListOrder(next) }
    }

    private fun channels(
        shelf: LibraryShelf,
        query: ChannelQuery,
    ) = combine(observeStations(query), library.favorites()) { stations, favorites ->
        LibraryUiState(loaded = true, shelf, stations.marked(favorites))
    }

    private fun numbered(content: Flow<LibraryUiState>) =
        content.map { state ->
            state.copy(stations = state.stations.mapIndexed { index, item -> item.copy(number = index + 1) })
        }

    /**
     * Swaps a favorite with the one above or below, which swaps their numbers. Not among those found by name, as the
     * order is of all of them.
     */
    public fun move(
        station: Station,
        up: Boolean,
    ) {
        val current = state.value
        if (current.shelf != LibraryShelf.Favorites || current.text.isNotEmpty()) return
        val order = current.stations.map { it.station }.toMutableList()
        val from = order.indexOfFirst { it.id == station.id }
        val to = if (up) from - 1 else from + 1
        if (from < 0 || to !in order.indices) return
        order.add(to, order.removeAt(from))
        viewModelScope.launch { library.orderFavorites(order.map { it.variants.map(Channel::key).toSet() }) }
    }

    private fun history() =
        combine(channels(LibraryShelf.History, ChannelQuery.Recent), watch.history()) { state, watched ->
            state.copy(watched = watched)
        }

    /** In all of its qualities, since they're one row. */
    public fun forget(station: Station) {
        viewModelScope.launch { library.forgetWatched(station.variants.map { it.key }.toSet()) }
    }

    public fun forget(title: TitleKey) {
        viewModelScope.launch { watch.forget(title) }
    }

    public fun clearHistory() {
        viewModelScope.launch {
            library.forgetEverythingWatched()
            watch.forgetEverything()
        }
    }

    public fun open(target: LibraryShelf) {
        shelf.value = target
    }

    public fun toggle(station: Station) {
        viewModelScope.launch { toggleFavorite(station) }
    }

    private companion object {
        const val KEEP_MILLIS = 5_000L
    }
}

/** The list the player zaps through. */
public val LibraryUiState.query: ChannelQuery
    get() = if (shelf == LibraryShelf.History) ChannelQuery.Recent else ChannelQuery.Favorites
