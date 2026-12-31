package app.zapitch.presentation.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.ReminderStore
import app.zapitch.domain.port.TitleReader
import app.zapitch.domain.port.UserLibrary
import app.zapitch.domain.sports.FixtureBoard
import app.zapitch.domain.sports.TeamNames
import app.zapitch.domain.usecase.FindByTopic
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.common.marked
import app.zapitch.presentation.common.searchAsTyped
import app.zapitch.presentation.guide.GuideNow
import app.zapitch.presentation.ondemand.TitleDownloads
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public data class SearchUiState(
    val text: String = "",
    val events: List<Fixture> = emptyList(),
    val titles: List<Title> = emptyList(),
    /** Movies and shows of the genre or the kind of list typed, whatever they're called. */
    val byTopic: List<Title> = emptyList(),
    val stations: List<StationItem> = emptyList(),
    /** Programmes in the guide, soonest first. */
    val programmes: List<FoundProgramme> = emptyList(),
    /** Kinds of which only opened categories can be searched. */
    val missing: Set<TitleKind> = emptySet(),
    val loading: Operation = Operation.Idle,
    /** New words are being looked for, so nothing found for them is shown yet. */
    val searching: Boolean = false,
) {
    val searchesEverything: Boolean get() = missing.isEmpty()

    val foundNothing: Boolean get() =
        !searching && text.isNotBlank() && events.isEmpty() && titles.isEmpty() && byTopic.isEmpty() &&
            stations.isEmpty() && programmes.isEmpty()
}

/** One search for events, movies, shows and channels. */
public class SearchViewModel(
    observeStations: ObserveStations,
    fixtures: Flow<List<Fixture>>,
    library: UserLibrary,
    private val board: FixtureBoard,
    private val clock: Clock,
    private val toggleFavorite: ToggleFavorite,
    private val titles: TitleReader,
    private val findByTopic: FindByTopic,
    private val downloads: TitleDownloads,
    private val sources: Set<SourceId>,
    guide: GuideNow,
    private val programmes: ProgrammeFinder,
    private val reminders: ReminderStore,
) : ViewModel() {
    private class Found(
        val text: String,
        val titles: List<Title> = emptyList(),
        val byTopic: List<Title> = emptyList(),
        val stations: List<Station> = emptyList(),
        val programmes: List<FoundProgramme> = emptyList(),
        val searching: Boolean = false,
    )

    private val text = MutableStateFlow("")

    private val found: Flow<Found> =
        text.searchAsTyped(
            isBlank = String::isBlank,
            empty = ::Found,
            searching = { Found(it, searching = true) },
        ) { current ->
            combine(
                titles.search(current, TitleKind.entries.toSet()),
                findByTopic(current, TitleKind.entries.toSet()),
                observeStations(ChannelQuery.Search(current)),
                flow { emit(programmes.find(current)) },
            ) { titles, byTopic, stations, programmes ->
                Found(current, titles, byTopic, stations, programmes)
            }
        }

    private val results: Flow<SearchUiState> =
        combine(
            found,
            // Events take a moment to work out. Until then, the ones already shown stay, or none the first time.
            fixtures.onStart { emit(state.value.events) },
            library.favorites(),
            reminders.reminders(),
        ) { found, all, favorites, set ->
            SearchUiState(
                found.text,
                if (found.searching) emptyList() else eventsFor(found.text, all),
                found.titles,
                found.byTopic,
                found.stations.marked(favorites),
                found.programmes.map { it.copy(reminded = set.reminderOf(it) != null) },
                searching = found.searching,
            )
        }

    public val state: StateFlow<SearchUiState> =
        combine(
            guide.fill(results, { it.stations }) { state, stations -> state.copy(stations = stations) },
            lists(titles),
        ) { results, lists ->
            results.copy(missing = lists.filter { !it.complete }.map { it.kind }.toSet(), loading = overall(lists))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), SearchUiState())

    public fun search(query: String) {
        text.value = query
    }

    /** Loads every movie and show, which is large and takes minutes, so only when asked. */
    public fun loadEverything() {
        viewModelScope.launch {
            // One that was never opened isn't known to be missing yet.
            TitleKind.entries
                .filter { it in state.value.missing || titles.categories(it).first().isEmpty() }
                .forEach { downloads.start(sources, it) }
        }
    }

    /** Like the guide: a programme still to come is remembered, or forgotten if it already was. */
    public fun toggleReminder(found: FoundProgramme) {
        if (found.onNow) return
        viewModelScope.launch {
            val set = reminders.reminders().first().reminderOf(found)
            if (set != null) {
                reminders.remove(set)
            } else {
                val programme = found.programme
                reminders.add(
                    Reminder(
                        found.station.preferred.key,
                        found.station.name,
                        programme.title,
                        programme.startMillis,
                        programme.endMillis,
                    ),
                )
            }
        }
    }

    private fun List<Reminder>.reminderOf(found: FoundProgramme): Reminder? =
        firstOrNull { it.startMillis == found.programme.startMillis && it.channel in found.station }

    public fun toggle(station: Station) {
        viewModelScope.launch { toggleFavorite(station) }
    }

    private class TitleList(
        val kind: TitleKind,
        val complete: Boolean,
        val download: Operation,
    )

    private fun lists(titles: TitleReader): Flow<List<TitleList>> =
        combine(
            TitleKind.entries.map { kind ->
                combine(titles.isComplete(kind), downloads.of(sources, kind)) { complete, download ->
                    TitleList(kind, complete, download)
                }
            },
        ) { it.toList() }

    private fun overall(lists: List<TitleList>): Operation {
        val all = lists.map { it.download }
        return all.firstOrNull { it == Operation.Running }
            ?: all.firstOrNull { it is Operation.Failed }
            ?: all.firstOrNull { it == Operation.Done }
            ?: Operation.Idle
    }

    private fun eventsFor(
        query: String,
        fixtures: List<Fixture>,
    ): List<Fixture> {
        val words = TeamNames.tokens(query)
        if (query.isBlank() || words.isEmpty()) return emptyList()
        val now = clock.epochMillis()
        return fixtures
            .filter { fixture -> matches(fixture, words) && board.window(fixture, now) != null }
            .take(MAX_EVENTS)
    }

    /** Every word must start one in the title, so "man c" finds Manchester City. */
    private fun matches(
        fixture: Fixture,
        words: Set<String>,
    ): Boolean {
        val title = TeamNames.tokens(fixture.title) + fixture.teams.flatMap(TeamNames::tokens)
        return words.all { word -> title.any { it.startsWith(word) } }
    }

    private companion object {
        const val MAX_EVENTS = 20
        const val KEEP_MILLIS = 5_000L
    }
}
