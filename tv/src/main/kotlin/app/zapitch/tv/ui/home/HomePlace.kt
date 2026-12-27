package app.zapitch.tv.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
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
import app.zapitch.presentation.common.StationItem
import app.zapitch.presentation.home.HomeLook
import app.zapitch.presentation.home.HomeUiState
import app.zapitch.tv.R
import app.zapitch.tv.player.ondemand.ProgressLine
import app.zapitch.tv.ui.component.CardItem
import app.zapitch.tv.ui.component.OperationMessage
import app.zapitch.tv.ui.component.PlaceholderCardRows
import app.zapitch.tv.ui.component.SoftText
import app.zapitch.tv.ui.component.TvCard
import app.zapitch.tv.ui.component.clockTime
import app.zapitch.tv.ui.component.minuteClock
import app.zapitch.tv.ui.component.qualitySummary
import app.zapitch.tv.ui.component.stationCard
import app.zapitch.tv.ui.ondemand.PosterCard
import app.zapitch.tv.ui.ondemand.PosterRow
import app.zapitch.tv.ui.ondemand.TitleBackdrop
import app.zapitch.tv.ui.ondemand.TitleRow
import app.zapitch.tv.ui.ondemand.WideCard
import app.zapitch.tv.ui.ondemand.episodeCode
import app.zapitch.tv.ui.ondemand.facts
import app.zapitch.tv.ui.ondemand.focusId
import app.zapitch.tv.ui.ondemand.posterWidth
import app.zapitch.tv.ui.ondemand.rememberBackdrop
import app.zapitch.tv.ui.ondemand.summary
import app.zapitch.tv.ui.shell.overPlaceMargins
import app.zapitch.tv.ui.sports.label

/** How much of the screen the card in focus gets, above the rows. */
private val featuredHeight = 226.dp

/** Its text keeps to the left, over the darkest part of the picture. */
private val featuredWidth = 500.dp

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
    look: HomeLook? = null,
    /** A card took focus: its title and wide picture, or nulls for anything but a movie or a show. */
    onLook: (TitleKey?, String?) -> Unit = { _, _ -> },
) {
    val loading = stringResource(R.string.loading_channels)
    if (state.waiting || state.isEmpty) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OperationMessage(state.refresh, running = loading)
            if (state.waiting) PlaceholderCardRows(loading) else Welcome(onBrowse, onFollow)
        }
        return
    }
    val rows =
        homeRows(state, onFixture, onContinue, onPlay, onReminder, onToggleFavorite, onTitle)
            .filter { it.cards.isNotEmpty() }
    var focusedRow by rememberSaveable { mutableStateOf<String?>(null) }
    var focused by rememberSaveable { mutableStateOf<String?>(null) }
    // By name rather than the card itself, which changes as programmes do.
    val row = rows.firstOrNull { it.id == focusedRow } ?: rows.first()
    val card = row.cards.firstOrNull { it.id == focused } ?: row.cards.first()
    val known = look?.takeIf { it.key == card.title }
    // No title: the menu marks Home, and the card in focus gets the room.
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().overPlaceMargins()) {
            known?.pictureUrl?.let { TitleBackdrop(rememberBackdrop(it, detailsKnown = true)) }
        }
        Column(Modifier.fillMaxSize()) {
            FeaturedCard(card.about, known, Modifier.height(featuredHeight).width(featuredWidth))
            OperationMessage(state.refresh, running = loading)
            HomeRows(
                rows,
                row.id,
                onFocus = { inRow, it ->
                    focusedRow = inRow.id
                    focused = it.id
                    onLook(it.title, it.pictureUrl)
                },
                Modifier.weight(1f),
            )
        }
    }
}

/** The card in focus, larger. A screen reader has already said the card, so it skips this. */
@Composable
private fun FeaturedCard(
    about: Featured,
    look: HomeLook?,
    modifier: Modifier,
) = Column(modifier.clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
        about.name,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.displaySmall,
    )
    val facts = look?.title?.let { facts(it, look.details) } ?: about.facts
    if (facts.isNotEmpty()) Text(facts, maxLines = 1, overflow = TextOverflow.Ellipsis)
    (look?.details?.plot ?: about.text)?.takeIf { it.isNotBlank() }?.let {
        Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
    }
    about.progress?.let {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ProgressLine(it, Modifier.width(166.dp), color = MaterialTheme.colorScheme.primary)
            about.progressText?.let { left -> Text(left, style = MaterialTheme.typography.titleSmall) }
        }
    }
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
): List<HomeRow> {
    val now = minuteClock()
    val stations: @Composable (List<StationItem>, ChannelQuery) -> List<HomeCard> = { items, query ->
        items.map { item ->
            val card = stationCard(item, now, { onPlay(query, it) }, onToggleFavorite)
            HomeCard(card.id, featured(item, now)) { TvCard(card, it) }
        }
    }
    return listOf(
        HomeRow(
            "events",
            stringResource(R.string.on_now_for_you),
            state.events.map { plain(fixtureCard(it, onFixture)) },
        ),
        HomeRow(
            "continue",
            stringResource(R.string.continue_watching),
            state.unfinished.map { continueCard(it, onContinue) },
        ),
        HomeRow("mylist", stringResource(R.string.my_list), state.myList.map { titleCard(it, onTitle) }),
        HomeRow(
            "reminders",
            stringResource(R.string.reminders),
            state.reminders.map { plain(reminderCard(it, onReminder)) },
        ),
        HomeRow("recent", stringResource(R.string.recent), stations(state.recent, ChannelQuery.Recent)),
        HomeRow("favorites", stringResource(R.string.favorites), stations(state.favorites, ChannelQuery.Favorites)),
        // Last, so what someone came back for comes first.
        HomeRow("newest", stringResource(R.string.recently_added), state.newest.map { titleCard(it, onTitle) }),
    )
}

/** A card that already says all there is. */
private fun plain(card: CardItem) = HomeCard(card.id, Featured(card.title, card.detail)) { TvCard(card, it) }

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
): HomeCard {
    val detail = continueDetail(item)
    return HomeCard(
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

private fun titleCard(
    title: Title,
    onTitle: (Title) -> Unit,
) = HomeCard(title.key.focusId, Featured(title.name, summary(title)), title.key) {
    Box(Modifier.width(posterWidth)) {
        PosterCard(title.name, title.posterUrl, summary(title), onClick = { onTitle(title) }, modifier = it)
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
