package app.zapitch.tv.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKind
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.search.FoundProgramme
import app.zapitch.presentation.search.SearchUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.PlaceTitle
import app.zapitch.tv.ui.component.PlaceholderRows
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvRow
import app.zapitch.tv.ui.component.TvTextField
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.component.dayDate
import app.zapitch.tv.ui.component.stationRows
import app.zapitch.tv.ui.ondemand.TitleRow
import app.zapitch.tv.ui.ondemand.focusId
import app.zapitch.tv.ui.ondemand.summary
import app.zapitch.tv.ui.shell.rememberFocus
import app.zapitch.tv.ui.sports.fixtureRows
import coil3.compose.AsyncImage

@Composable
fun SearchPlace(
    state: SearchUiState,
    onSearch: (String) -> Unit,
    onFixture: (Fixture) -> Unit,
    onTitle: (Title) -> Unit,
    onLoadEverything: () -> Unit,
    onPlay: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    /** Plays what's on now, or sets or clears a reminder for what's to come. */
    onProgramme: (FoundProgramme) -> Unit = {},
) {
    val field = rememberTextFieldState(state.text)
    val search by rememberUpdatedState(onSearch)
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { search(it) } }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PlaceTitle(stringResource(R.string.search))
        TvTextField(
            state = field,
            label = stringResource(R.string.search_hint),
            modifier = Modifier.rememberFocus("search"),
            imeAction = ImeAction.Search,
        )
        if (state.foundNothing) SoftText(stringResource(R.string.found_nothing))
        if (state.searching) {
            PlaceholderRows(stringResource(R.string.searching))
            return@Column
        }
        LazyColumn(
            Modifier.fillMaxSize().focusRestorer(),
            contentPadding = PaddingValues(bottom = 27.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (state.events.isNotEmpty()) {
                heading("events", R.string.events)
                fixtureRows(state.events, followed = { false }, showDates = true, onOpen = onFixture)
            }
            if (state.programmes.isNotEmpty()) {
                heading("programmes", R.string.on_tv)
                programmeRows(state.programmes, onProgramme)
            }
            if (state.byTopic.isNotEmpty()) {
                item("topic") { TitleRow(stringResource(R.string.by_genre), "topic", state.byTopic, onTitle) }
            }
            if (state.titles.isNotEmpty()) {
                heading("titles", R.string.movies_and_shows)
                titleRows(state.titles, onTitle)
            }
            if (state.stations.isNotEmpty()) {
                heading("channels", R.string.channels)
                stationRows(state.stations, onPlay, onToggleFavorite)
            }
            if (!state.searchesEverything) item("everything") { SearchEverything(state.loading, onLoadEverything) }
        }
    }
}

private fun LazyListScope.titleRows(
    titles: List<Title>,
    onTitle: (Title) -> Unit,
) = items(titles, key = { it.key.focusId }) { title ->
    val kind = stringResource(if (title.key.kind == TitleKind.Movie) R.string.movies else R.string.shows)
    TvRow(
        title = title.name,
        onClick = { onTitle(title) },
        modifier = Modifier.rememberFocus(title.key.focusId),
        detail = listOf(kind, summary(title)).filter { it.isNotEmpty() }.joinToString("  ·  "),
        leading = {
            AsyncImage(title.posterUrl, contentDescription = null, Modifier.size(width = 32.dp, height = 46.dp))
        },
    )
}

private fun LazyListScope.programmeRows(
    programmes: List<FoundProgramme>,
    onProgramme: (FoundProgramme) -> Unit,
) = items(programmes, key = { "programme/${it.station.id}/${it.programme.startMillis}" }) { found ->
    val start = found.programme.startMillis
    val time = if (found.onNow) stringResource(R.string.on_now) else dayDate(start) + "  " + clockTime(start)
    TvRow(
        title = found.programme.title,
        onClick = { onProgramme(found) },
        modifier = Modifier.rememberFocus("programme/${found.station.id}/$start"),
        supporting = "$time  ·  ${found.station.name}",
        mark = R.drawable.ic_bell.takeIf { found.reminded },
        leading = { AsyncImage(found.station.preferred.logoUrl, contentDescription = null, Modifier.size(32.dp)) },
    )
}

@Composable
private fun SearchEverything(
    loading: Operation,
    onLoad: () -> Unit,
) {
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TvRow(
            title = stringResource(R.string.search_everything),
            onClick = onLoad,
            modifier = Modifier.rememberFocus("everything"),
            detail = stringResource(R.string.search_everything_size),
            leading = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, Modifier.size(24.dp)) },
        )
        OperationMessage(loading, running = stringResource(R.string.loading_everything))
    }
}

private fun LazyListScope.heading(
    key: String,
    text: Int,
) = item("heading/$key") { SoftText(stringResource(text)) }
