package app.zapitch.presentation.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.Station
import app.zapitch.domain.port.UserLibrary
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.common.marked
import app.zapitch.presentation.common.searchAsTyped
import app.zapitch.presentation.guide.GuideNow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public data class ChannelSearchUiState(
    val text: String = "",
    val stations: List<StationItem> = emptyList(),
    /** New words are being looked for, so nothing found for them is shown yet. */
    val searching: Boolean = false,
) {
    val foundNothing: Boolean get() = !searching && text.isNotBlank() && stations.isEmpty()
}

/** Channels by name, in every country and category the profile sees. */
public class ChannelSearchViewModel(
    observeStations: ObserveStations,
    library: UserLibrary,
    private val toggleFavorite: ToggleFavorite,
    guide: GuideNow,
) : ViewModel() {
    private val text = MutableStateFlow("")

    private val found =
        text.searchAsTyped(
            isBlank = String::isBlank,
            empty = ::ChannelSearchUiState,
            searching = { ChannelSearchUiState(it, searching = true) },
        ) { current ->
            combine(observeStations(ChannelQuery.Search(current)), library.favorites()) { stations, favorites ->
                ChannelSearchUiState(current, stations.marked(favorites))
            }
        }

    public val state: StateFlow<ChannelSearchUiState> =
        guide
            .fill(found, { it.stations }) { state, stations -> state.copy(stations = stations) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), ChannelSearchUiState())

    public fun search(query: String) {
        text.value = query
    }

    public fun toggle(station: Station) {
        viewModelScope.launch { toggleFavorite(station) }
    }

    private companion object {
        const val KEEP_MILLIS = 5_000L
    }
}
