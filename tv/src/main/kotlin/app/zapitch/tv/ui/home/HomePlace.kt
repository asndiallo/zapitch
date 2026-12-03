package app.zapitch.tv.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.Station
import app.zapitch.domain.model.logoUrl
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.home.HomeUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.CardItem
import app.zapitch.tv.ui.component.CardRow
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.PlaceTitle
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.component.qualitySummary
import app.zapitch.tv.ui.ondemand.PosterCard
import app.zapitch.tv.ui.ondemand.episodeCode
import app.zapitch.tv.ui.ondemand.focusId
import app.zapitch.tv.ui.shell.rememberFocus
import app.zapitch.tv.ui.sports.fixtureTime

@Composable
fun HomePlace(
    state: HomeUiState,
    onFixture: (Fixture) -> Unit,
    onContinue: (ContinueItem) -> Unit,
    onPlay: (ChannelQuery, Station) -> Unit,
    onReminder: (Reminder) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    onBrowse: () -> Unit,
    onFollow: () -> Unit,
) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PlaceTitle(stringResource(R.string.home))
        OperationMessage(state.refresh, running = stringResource(R.string.loading_channels))
        if (state.loaded && state.isEmpty) Welcome(onBrowse, onFollow)
        CardRow("events", stringResource(R.string.on_now_for_you), state.events.map { fixtureCard(it, onFixture) })
        ContinueRow(state.unfinished, onContinue)
        CardRow("reminders", stringResource(R.string.reminders), state.reminders.map { reminderCard(it, onReminder) })
        CardRow(
            "recent",
            stringResource(R.string.recent),
            state.recent.map { stationCard(it, ChannelQuery.Recent, onPlay, onToggleFavorite) },
        )
        CardRow(
            "favorites",
            stringResource(R.string.favorites),
            state.favorites.map { stationCard(it, ChannelQuery.Favorites, onPlay, onToggleFavorite) },
        )
    }
}

@Composable
private fun ContinueRow(
    items: List<ContinueItem>,
    onContinue: (ContinueItem) -> Unit,
) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SoftText(stringResource(R.string.continue_watching))
        LazyRow(
            Modifier.focusRestorer(),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(items, key = { it.playable.title.focusId }) { item ->
                val season = item.season
                val number = item.number
                Box(Modifier.width(112.dp)) {
                    PosterCard(
                        name = item.name,
                        posterUrl = item.posterUrl,
                        detail = if (season != null && number != null) episodeCode(season, number) else "",
                        onClick = { onContinue(item) },
                        modifier = Modifier.rememberFocus("continue/${item.playable.title.focusId}"),
                        progress = item.progress.fraction,
                    )
                }
            }
        }
    }
}

@Composable
private fun Welcome(
    onBrowse: () -> Unit,
    onFollow: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SoftText(stringResource(R.string.home_empty))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onBrowse) { Text(stringResource(R.string.browse_live)) }
            OutlinedButton(onClick = onFollow) { Text(stringResource(R.string.choose_teams)) }
        }
    }
}

@Composable
private fun fixtureCard(
    fixture: Fixture,
    onOpen: (Fixture) -> Unit,
): CardItem {
    val channels = pluralStringResource(R.plurals.on_channels, fixture.channels.size, fixture.channels.size)
    return CardItem(
        fixture.id,
        fixture.title,
        "${fixtureTime(fixture, withDate = false)}  ·  $channels",
        onClick = { onOpen(fixture) },
        logoUrl = fixture.logoUrl,
    )
}

@Composable
private fun reminderCard(
    reminder: Reminder,
    onPlay: (Reminder) -> Unit,
) = CardItem(
    // Ids of station cards are channel ids; these can't be mistaken for them.
    "reminder/${reminder.channel.source.value}/${reminder.channel.id}/${reminder.startMillis}",
    reminder.title,
    "${clockTime(reminder.startMillis)}  ·  ${reminder.channelName}",
    onClick = { onPlay(reminder) },
)

@Composable
private fun stationCard(
    item: StationItem,
    query: ChannelQuery,
    onPlay: (ChannelQuery, Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
) = CardItem(
    item.station.id,
    item.station.name,
    item.now?.title ?: qualitySummary(item.station).orEmpty(),
    onClick = { onPlay(query, item.station) },
    onLongClick = { onToggleFavorite(item.station) },
    logoUrl = item.station.preferred.logoUrl,
)
