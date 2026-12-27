package app.zapitch.presentation.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Category
import app.zapitch.domain.model.CategoryKey
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ChannelView
import app.zapitch.domain.model.Section
import app.zapitch.domain.model.Station
import app.zapitch.domain.port.CatalogReader
import app.zapitch.domain.port.UserLibrary
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.common.marked
import app.zapitch.presentation.guide.GuideNow
import app.zapitch.presentation.guide.NowNext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public data class ChannelBrowserUiState(
    val loaded: Boolean = false,
    val groups: List<String> = emptyList(),
    val group: String? = null,
    val categories: List<Category> = emptyList(),
    val category: CategoryKey? = null,
    val stations: List<StationItem> = emptyList(),
    val view: ChannelView = ChannelView.List,
    /** The chosen category's channels are still being read. */
    val loadingStations: Boolean = false,
)

/** What's on a channel, for whoever stops on it in the list. */
public data class StationDetails(
    val station: Station,
    val guide: NowNext = NowNext(),
)

/** Country, then category, then channel: three short lists in place of one very long one. */
public class ChannelBrowserViewModel(
    section: Section,
    catalog: CatalogReader,
    observeStations: ObserveStations,
    private val library: UserLibrary,
    private val toggleFavorite: ToggleFavorite,
    guide: GuideNow,
) : ViewModel() {
    private data class Choice(
        val group: String? = null,
        val category: CategoryKey? = null,
    )

    private data class Place(
        val groups: List<String>,
        val group: String?,
        val categories: List<Category>,
        val category: CategoryKey?,
    )

    private val choice = MutableStateFlow(Choice())

    /** A choice that no longer exists, for example after hiding a country, falls back to the first. */
    private val place: Flow<Place> =
        combine(catalog.visibleCategories(), choice) { all, choice ->
            val own = all.filter { it.section == section }
            val groups = own.map { it.group }.distinct()
            val group = choice.group?.takeIf { it in groups } ?: groups.firstOrNull()
            val categories = own.filter { it.group == group }
            val category = categories.firstOrNull { it.key == choice.category } ?: categories.firstOrNull()
            Place(groups, group, categories, category?.key)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val stations: Flow<Pair<CategoryKey?, List<Station>>> =
        place
            .map { it.category }
            .distinctUntilChanged()
            .flatMapLatest { category ->
                if (category == null) {
                    flowOf(null to emptyList())
                } else {
                    // Nothing read yet, so the categories show while a large one's channels load. Coming back to
                    // channels already shown, they stay until read again: a row that leaves loses the remote's focus.
                    observeStations(ChannelQuery.InCategory(category))
                        .map<List<Station>, Pair<CategoryKey?, List<Station>>> { category to it }
                        .onStart { if (!shows(category)) emit(null to emptyList()) }
                }
            }

    public val state: StateFlow<ChannelBrowserUiState> =
        guide
            .fill(
                combine(place, stations, library.favorites(), library.channelView(), ::uiState),
                { it.stations },
            ) { state, stations ->
                state.copy(stations = stations)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), ChannelBrowserUiState())

    private val looking = MutableStateFlow<Station?>(null)

    /** The channel someone stopped on, or the first one. Reading its guide opens no stream. */
    @OptIn(ExperimentalCoroutinesApi::class)
    public val details: StateFlow<StationDetails?> =
        combine(looking, state) { station, state -> station ?: state.stations.firstOrNull()?.station }
            .distinctUntilChangedBy { it?.id }
            .transformLatest { station ->
                // Moving through a list passes many channels, and only the one stopped on is read.
                if (looking.value != null) delay(SETTLE_MILLIS)
                if (station == null) emit(null) else emitAll(guide.of(station).map { StationDetails(station, it) })
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), null)

    public fun look(station: Station) {
        looking.value = station
    }

    public fun openGroup(group: String) {
        looking.value = null
        choice.update { Choice(group = group) }
    }

    public fun openCategory(category: Category) {
        looking.value = null
        choice.update { Choice(category.group, category.key) }
    }

    /** Between a list and tiles, kept for the profile. */
    public fun switchView() {
        val next = if (state.value.view == ChannelView.List) ChannelView.Tiles else ChannelView.List
        viewModelScope.launch { library.setChannelView(next) }
    }

    public fun toggle(station: Station) {
        viewModelScope.launch { toggleFavorite(station) }
    }

    private fun shows(category: CategoryKey) = state.value.let { it.category == category && !it.loadingStations }

    private fun uiState(
        place: Place,
        stations: Pair<CategoryKey?, List<Station>>,
        favorites: Set<ChannelKey>,
        view: ChannelView,
    ) = ChannelBrowserUiState(
        loaded = true,
        groups = place.groups,
        group = place.group,
        categories = place.categories,
        category = place.category,
        // Never shows one category's channels under another's name while the next ones load.
        stations = if (stations.first == place.category) stations.second.marked(favorites) else emptyList(),
        view = view,
        loadingStations = place.category != null && stations.first != place.category,
    )

    private companion object {
        const val KEEP_MILLIS = 5_000L
        const val SETTLE_MILLIS = 250L
    }
}
