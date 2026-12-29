package app.zapitch.tv.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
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
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.logoUrl
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.home.HomeUiState
import app.zapitch.presentation.ondemand.TitleLook
import app.zapitch.tv.R
import app.zapitch.tv.ui.component.CardItem
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.PlaceholderCardRows
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvCard
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.component.minuteClock
import app.zapitch.tv.ui.component.qualitySummary
import app.zapitch.tv.ui.component.stationCard
import app.zapitch.tv.ui.featured.CardRow
import app.zapitch.tv.ui.featured.Featured
import app.zapitch.tv.ui.featured.FeaturedPlace
import app.zapitch.tv.ui.featured.RowCard
import app.zapitch.tv.ui.featured.suggestionRows
import app.zapitch.tv.ui.ondemand.WideCard
import app.zapitch.tv.ui.ondemand.episodeCode
import app.zapitch.tv.ui.ondemand.facts
import app.zapitch.tv.ui.ondemand.focusId
import app.zapitch.tv.ui.ondemand.titleCard
import app.zapitch.tv.ui.sports.label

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
    look: TitleLook? = null,
    /** A card took focus: its title and wide picture, or nulls for anything but a movie or a show. */
    onLook: (TitleKey?, String?) -> Unit = { _, _ -> },
) {
    val loading = stringResource(R.string.loading_channels)
    if (state.waiting || state.isEmpty) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Trouble(state.refresh)
            if (state.waiting) PlaceholderCardRows(loading) else Welcome(onBrowse, onFollow)
        }
        return
    }
    val rows =
        homeRows(state, onFixture, onContinue, onPlay, onReminder, onToggleFavorite, onTitle)
    FeaturedPlace(rows, look, onLook, notice = { Trouble(state.refresh) })
}

/** Channels download without a word, as nothing here waits for them. Only trouble is worth saying. */
@Composable
private fun Trouble(refresh: Operation) {
    if (refresh is Operation.Failed) OperationMessage(refresh, running = "")
}

@Composable
private fun homeRows(
    state: HomeUiState,
    onFixture: (Fixture) -> Unit,
    onContinue: (ContinueItem) -> Unit,
    onPlay: (ChannelQuery, Station) -> Unit,
    onReminder: (Reminder) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    onTitle: (Title) -> Unit,
): List<CardRow> {
    val now = minuteClock()
    val stations: @Composable (List<StationItem>, ChannelQuery) -> List<RowCard> = { items, query ->
        items.map { item ->
            val card = stationCard(item, now, { onPlay(query, it) }, onToggleFavorite)
            RowCard(card.id, featured(item, now)) { TvCard(card, it) }
        }
    }
    return listOf(
        CardRow(
            "continue",
            stringResource(R.string.continue_watching),
            state.unfinished.map { continueCard(it, onContinue) },
        ),
        CardRow("mylist", stringResource(R.string.my_list), state.myList.map { titleCard(it, onTitle) }),
        CardRow("newest", stringResource(R.string.recently_added), state.newest.map { titleCard(it, onTitle) }),
    ) + suggestionRows(state.suggestions, onTitle) +
        listOf(
            // Worked out a moment after the rest, so it comes under what's there from the start.
            CardRow(
                "events",
                stringResource(R.string.on_now_for_you),
                state.events.map { plain(fixtureCard(it, onFixture)) },
            ),
            CardRow(
                "reminders",
                stringResource(R.string.reminders),
                state.reminders.map { plain(reminderCard(it, onReminder)) },
            ),
            CardRow("recent", stringResource(R.string.recent), stations(state.recent, ChannelQuery.Recent)),
            CardRow("favorites", stringResource(R.string.favorites), stations(state.favorites, ChannelQuery.Favorites)),
        )
}

/** A card that already says all there is. */
private fun plain(card: CardItem) = RowCard(card.id, Featured(card.title, card.detail)) { TvCard(card, it) }

/** What's on leads, as that's what someone chooses by. */
@Composable
private fun featured(
    item: StationItem,
    now: Long,
): Featured {
    val name = item.station.name
    val programme = item.now ?: return Featured(name, qualitySummary(item.station).orEmpty())
    return Featured(
        programme.title,
        "$name  ·  ${clockTime(programme.startMillis)} – ${clockTime(programme.endMillis)}",
        programme.description,
        programme.fraction(now),
    )
}

@Composable
private fun continueCard(
    item: ContinueItem,
    onContinue: (ContinueItem) -> Unit,
): RowCard {
    val detail = continueDetail(item)
    return RowCard(
        item.playable.title.focusId,
        Featured(item.name, facts = "", progress = item.progress.fraction, progressText = detail),
        item.playable.title,
        item.backdropUrl,
    ) {
        WideCard(
            name = item.name,
            pictureUrl = item.backdropUrl,
            posterUrl = item.posterUrl,
            detail = detail,
            progress = item.progress.fraction,
            onClick = { onContinue(item) },
            modifier = it,
        )
    }
}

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
