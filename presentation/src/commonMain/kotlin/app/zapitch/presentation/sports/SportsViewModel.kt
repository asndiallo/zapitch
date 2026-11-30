package app.zapitch.presentation.sports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.FixtureWindow
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.Sport
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.FollowStore
import app.zapitch.domain.sports.FixtureBoard
import app.zapitch.presentation.common.minuteTicks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** What's on now, later today, and after that. */
public class SportsViewModel(
    fixtures: Flow<List<Fixture>>,
    follows: FollowStore,
    private val board: FixtureBoard,
    clock: Clock,
) : ViewModel() {
    private data class Choice(
        val window: FixtureWindow = FixtureWindow.LiveNow,
        /** Null until the user picks one, so following something can change the default. */
        val filter: FixtureFilter? = null,
    )

    private val choice = MutableStateFlow(Choice())

    public val state: StateFlow<SportsUiState> =
        combine(fixtures, follows.follows(), choice, minuteTicks(clock), ::uiState)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), SportsUiState())

    public fun show(window: FixtureWindow): Unit = choice.update { it.copy(window = window) }

    public fun filter(filter: FixtureFilter): Unit = choice.update { it.copy(filter = filter) }

    private fun uiState(
        fixtures: List<Fixture>,
        follows: Follows,
        choice: Choice,
        now: Long,
    ): SportsUiState {
        val byWindow = fixtures.groupBy { board.window(it, now) }
        val shown = byWindow[choice.window].orEmpty()
        val filters = filters(shown, follows)
        val default = if (follows.isEmpty) FixtureFilter.All else FixtureFilter.ForYou
        val filter = choice.filter?.takeIf { it in filters } ?: default
        val rows =
            board
                .arrange(shown.filter { matches(it, filter, follows) }, follows)
                .map { FixtureRow(it, board.followsTeam(it, follows), choice.window == FixtureWindow.LiveNow) }
        return SportsUiState(
            loaded = true,
            window = choice.window,
            counts = FixtureWindow.entries.associateWith { byWindow[it].orEmpty().size },
            filters = filters,
            filter = filter,
            rows = rows,
        )
    }

    private fun filters(
        shown: List<Fixture>,
        follows: Follows,
    ): List<FixtureFilter> {
        val present = shown.map { it.sport }.toSet()
        return buildList {
            if (!follows.isEmpty) add(FixtureFilter.ForYou)
            add(FixtureFilter.All)
            Sport.entries
                .filter { it in present }
                // Followed sports come first. The sort keeps the order otherwise.
                .sortedByDescending { it in follows.sports }
                .forEach { add(FixtureFilter.OfSport(it)) }
        }
    }

    private fun matches(
        fixture: Fixture,
        filter: FixtureFilter,
        follows: Follows,
    ): Boolean =
        when (filter) {
            FixtureFilter.All -> true
            FixtureFilter.ForYou -> board.isForYou(fixture, follows)
            is FixtureFilter.OfSport -> fixture.sport == filter.sport
        }

    private companion object {
        const val KEEP_MILLIS = 5_000L
    }
}
