package app.zapitch.presentation.sports

import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.FixtureWindow
import app.zapitch.domain.model.Sport

public sealed interface FixtureFilter {
    public data object All : FixtureFilter

    /** Followed teams and sports. */
    public data object ForYou : FixtureFilter

    public data class OfSport(
        val sport: Sport,
    ) : FixtureFilter
}

public data class FixtureRow(
    val fixture: Fixture,
    val followed: Boolean,
    val live: Boolean,
)

public data class SportsUiState(
    val loaded: Boolean = false,
    val window: FixtureWindow = FixtureWindow.LiveNow,
    val counts: Map<FixtureWindow, Int> = emptyMap(),
    val filters: List<FixtureFilter> = listOf(FixtureFilter.All),
    val filter: FixtureFilter = FixtureFilter.All,
    val rows: List<FixtureRow> = emptyList(),
)
