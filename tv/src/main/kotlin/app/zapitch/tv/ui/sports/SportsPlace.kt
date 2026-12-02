package app.zapitch.tv.ui.sports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.FixtureWindow
import app.zapitch.presentation.sports.FixtureFilter
import app.zapitch.presentation.sports.SportsUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.PlaceTitle
import app.zapitch.tv.ui.component.Segments
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.shell.LocalFocusMemory

/** The views of Sports: three of events, and the channels themselves. */
enum class SportsTab(
    val window: FixtureWindow?,
) {
    LiveNow(FixtureWindow.LiveNow),
    Today(FixtureWindow.Today),
    Upcoming(FixtureWindow.Upcoming),
    Channels(null),
}

@Composable
fun SportsPlace(
    state: SportsUiState,
    tab: SportsTab,
    onTab: (SportsTab) -> Unit,
    onFilter: (FixtureFilter) -> Unit,
    onOpen: (Fixture) -> Unit,
    channels: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PlaceTitle(stringResource(R.string.section_sports))
        Segments("sports", SportsTab.entries, tab, label = { tabLabel(it, state) }, onSelect = onTab)
        if (tab == SportsTab.Channels) {
            channels()
        } else {
            Segments(
                "filter",
                state.filters,
                state.filter,
                label = { stringResource(it.label) },
                onSelect = onFilter,
                icon = { (it as? FixtureFilter.OfSport)?.sport?.icon },
            )
            Events(state, onOpen)
        }
    }
}

@Composable
private fun Events(
    state: SportsUiState,
    onOpen: (Fixture) -> Unit,
) {
    if (state.loaded && state.rows.isEmpty()) SoftText(stringResource(R.string.no_fixtures))
    val list = rememberLazyListState()
    val memory = LocalFocusMemory.current
    LaunchedEffect(state.window, state.filter) { if (!memory.restoring) list.scrollToItem(0) }
    LazyColumn(
        Modifier.fillMaxSize().focusRestorer(),
        state = list,
        contentPadding = PaddingValues(bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        fixtureRows(
            fixtures = state.rows.map { it.fixture },
            followed = { fixture -> state.rows.any { it.followed && it.fixture.id == fixture.id } },
            showDates = state.window == FixtureWindow.Upcoming,
            onOpen = onOpen,
        )
    }
}

@Composable
private fun tabLabel(
    tab: SportsTab,
    state: SportsUiState,
): String {
    val window = tab.window ?: return stringResource(R.string.channels)
    return stringResource(R.string.window_count, stringResource(window.label), state.counts[window] ?: 0)
}

private val FixtureFilter.label: Int
    get() =
        when (this) {
            FixtureFilter.All -> R.string.all_sports
            FixtureFilter.ForYou -> R.string.for_you
            is FixtureFilter.OfSport -> sport.label
        }
