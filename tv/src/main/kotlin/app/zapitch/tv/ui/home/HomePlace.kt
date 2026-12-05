package app.zapitch.tv.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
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
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.logoUrl
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.home.HomeUiState
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.CardItem
import app.zapitch.tv.ui.component.CardRow
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.component.qualitySummary
import app.zapitch.tv.ui.ondemand.PosterCard
import app.zapitch.tv.ui.ondemand.PosterRow
import app.zapitch.tv.ui.ondemand.TitleRow
import app.zapitch.tv.ui.ondemand.episodeCode
import app.zapitch.tv.ui.ondemand.focusId
import app.zapitch.tv.ui.sports.label
import kotlinx.coroutines.delay

@Composable
fun HomePlace(
    state: HomeUiState,
    onFixture: (Fixture) -> Unit,
    onContinue: (ContinueItem) -> Unit,
    onPlay: (ChannelQuery, Station) -> Unit,
    onReminder: (Reminder) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    onTitle: (Title) -> Unit,
    onBrowse: () -> Unit,
    onFollow: () -> Unit,
) {
    val now = minuteClock()
    // No title: the menu marks Home, and the rows get the room.
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OperationMessage(state.refresh, running = stringResource(R.string.loading_channels))
        if (state.loaded && state.isEmpty) Welcome(onBrowse, onFollow)
        CardRow("events", stringResource(R.string.on_now_for_you), state.events.map { fixtureCard(it, onFixture) })
        ContinueRow(state.unfinished, onContinue)
        MyListRow(state.myList, onTitle)
        CardRow("reminders", stringResource(R.string.reminders), state.reminders.map { reminderCard(it, onReminder) })
        CardRow(
            "recent",
            stringResource(R.string.recent),
            state.recent.map { stationCard(it, now, ChannelQuery.Recent, onPlay, onToggleFavorite) },
        )
        CardRow(
            "favorites",
            stringResource(R.string.favorites),
            state.favorites.map { stationCard(it, now, ChannelQuery.Favorites, onPlay, onToggleFavorite) },
        )
    }
}

@Composable
private fun ContinueRow(
    items: List<ContinueItem>,
    onContinue: (ContinueItem) -> Unit,
) = PosterRow(stringResource(R.string.continue_watching), "continue", items, {
    it.playable.title.focusId
}) { item, modifier ->
    PosterCard(
        name = item.name,
        posterUrl = item.posterUrl,
        detail = continueDetail(item),
        onClick = { onContinue(item) },
        modifier = modifier,
        progress = item.progress.fraction,
    )
}

@Composable
private fun MyListRow(
    titles: List<Title>,
    onTitle: (Title) -> Unit,
) = TitleRow(stringResource(R.string.my_list), "mylist", titles, onTitle)

/** The episode for a show, and for a film how long is left, as streaming apps say it. */
@Composable
private fun continueDetail(item: ContinueItem): String {
    val season = item.season
    val number = item.number
    if (season != null && number != null) return episodeCode(season, number)
    val left = ((item.progress.durationMillis - item.progress.positionMillis) / MILLIS_PER_MINUTE).toInt()
    return if (left > 0) pluralStringResource(R.plurals.minutes_left, left, left) else ""
}

private const val MILLIS_PER_MINUTE = 60_000L

/** The time now, a new value each minute, for what's on now to move along. */
@Composable
private fun minuteClock(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(MILLIS_PER_MINUTE - value % MILLIS_PER_MINUTE)
            value = System.currentTimeMillis()
        }
    }
    return now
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
        "${stringResource(fixture.sport.label)}  ·  $channels",
        onClick = { onOpen(fixture) },
        logoUrl = fixture.logoUrl,
        live = true,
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
    now: Long,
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
    progress = item.now?.fraction(now),
)
