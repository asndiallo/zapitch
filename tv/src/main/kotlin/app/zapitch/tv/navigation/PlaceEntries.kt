package app.zapitch.tv.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.core.ProfileServices
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.Section
import app.zapitch.domain.model.Station
import app.zapitch.presentation.browse.ChannelBrowserViewModel
import app.zapitch.presentation.guide.GuideViewModel
import app.zapitch.presentation.home.HomeViewModel
import app.zapitch.presentation.library.LibraryViewModel
import app.zapitch.presentation.library.query
import app.zapitch.presentation.search.ProgrammeFinder
import app.zapitch.presentation.search.SearchViewModel
import app.zapitch.presentation.sports.SportsViewModel
import app.zapitch.tv.R
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.player.PlaybackStatusMessage
import app.zapitch.tv.player.VideoOptions
import app.zapitch.tv.player.VideoSurface
import app.zapitch.tv.ui.component.PlaceTitle
import app.zapitch.tv.ui.guide.GuideMoves
import app.zapitch.tv.ui.guide.GuidePlace
import app.zapitch.tv.ui.home.HomePlace
import app.zapitch.tv.ui.library.HistoryActions
import app.zapitch.tv.ui.library.LibraryPlace
import app.zapitch.tv.ui.library.MyListActions
import app.zapitch.tv.ui.live.ChannelBrowser
import app.zapitch.tv.ui.live.LiveCorner
import app.zapitch.tv.ui.search.SearchPlace
import app.zapitch.tv.ui.sports.SportsPlace
import app.zapitch.tv.ui.sports.SportsTab
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private fun player(
    query: ChannelQuery,
    station: Station,
    fromLiveTv: Boolean = false,
) = Route.Player(query, station.preferred.key, fromLiveTv)

/** Its channel alone, as it may no longer be in any list. */
internal fun reminded(reminder: Reminder) =
    Route.Player(ChannelQuery.Exactly(listOf(reminder.channel)), reminder.channel)

@Composable
internal fun HomeEntry(
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    onGo: (Route) -> Unit,
    onBrowse: () -> Unit,
    onFollow: () -> Unit,
) {
    val viewModel =
        // A profile's sources decide what to refresh.
        viewModel(key = "home-${profile.sources}") {
            HomeViewModel(
                services.observeStations,
                services.library,
                services.fixtures,
                services.follows,
                container.core.fixtureBoard,
                container.core.clock,
                services.toggleFavorite,
                services.watch,
                { container.core.refreshSources.stale(profile.sources) },
                services.guideNow,
                services.reminders,
                services.titles,
                container.core.titleDetails,
                services.suggest,
            )
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val look by viewModel.look.collectAsStateWithLifecycle()
    HomePlace(
        state = state,
        onFixture = { onGo(Route.Fixture(it.id)) },
        onContinue = { onGo(Route.Watch(it.playable)) },
        onPlay = { query, station -> onGo(player(query, station)) },
        onReminder = { onGo(reminded(it)) },
        onToggleFavorite = viewModel::toggle,
        onTitle = { onGo(Route.TitlePage(it.key)) },
        onBrowse = onBrowse,
        onFollow = onFollow,
        look = look,
        onLook = viewModel::look,
    )
}

@Composable
internal fun LiveTvEntry(
    container: AppContainer,
    services: ProfileServices,
    visits: LiveVisits,
    onGo: (Route) -> Unit,
) {
    val corner = visits.corner
    val playback by container.core.playbackSettings.settings
        .collectAsStateWithLifecycle()
    val shown = corner?.let { cornerOf(visits, it, playback.whileBrowsing.minutes.minutes) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PlaceTitle(stringResource(R.string.section_live))
        Browser(Section.LiveTv, services, shown, onGo)
    }
}

/** Null until its channel is known. */
@Composable
private fun cornerOf(
    visits: LiveVisits,
    route: Route.Player,
    idle: Duration,
): LiveCorner? {
    val visit = remember(route) { visits.of(route) }
    val state by visit.viewModel.state.collectAsStateWithLifecycle()
    val station = state.station ?: return null
    return LiveCorner(station, visits::expand, visits::stopCorner, idle) {
        // Matching the TV's refresh rate would darken the lists too.
        VideoSurface(visit.player?.player, VideoOptions())
        visit.player?.let {
            val status by it.status.collectAsStateWithLifecycle()
            PlaybackStatusMessage(status, state.error)
        }
    }
}

@Composable
private fun Browser(
    section: Section,
    services: ProfileServices,
    corner: LiveCorner?,
    onGo: (Route) -> Unit,
) {
    val viewModel =
        viewModel(key = "browse-$section") {
            ChannelBrowserViewModel(
                section,
                services.catalog,
                services.observeStations,
                services.library,
                services.toggleFavorite,
                services.guideNow,
            )
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val details by viewModel.details.collectAsStateWithLifecycle()
    val lastPlayed by services.lastPlayed.channel.collectAsStateWithLifecycle()
    ChannelBrowser(
        state = state,
        lastPlayed = lastPlayed,
        onGroup = viewModel::openGroup,
        onCategory = viewModel::openCategory,
        onPlay = { query, station ->
            if (corner?.station?.id ==
                station.id
            ) {
                corner.onExpand()
            } else {
                onGo(player(query, station, fromLiveTv = section == Section.LiveTv))
            }
        },
        onToggleFavorite = viewModel::toggle,
        onSwitchView = viewModel::switchView,
        corner = corner,
        details = details,
        onLook = viewModel::look,
    )
}

@Composable
internal fun GuideEntry(
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    onGo: (Route) -> Unit,
) {
    val viewModel =
        viewModel(key = "guide-${profile.sources}") {
            GuideViewModel(
                profile.sources,
                services.observeStations,
                services.guide,
                container.core.guideDownloads,
                container.core.clock,
                services.reminders,
            )
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    GuidePlace(
        state = state,
        moves = GuideMoves(viewModel::up, viewModel::down, viewModel::left, viewModel::right),
        onTab = viewModel::open,
        onRefresh = viewModel::refresh,
        onPlay = { onGo(player(state.query, it)) },
        onToggleReminder = viewModel::toggleReminder,
        onDay = viewModel::showDay,
    )
}

@Composable
internal fun SportsEntry(
    container: AppContainer,
    services: ProfileServices,
    onGo: (Route) -> Unit,
) {
    val viewModel =
        viewModel(key = "sports") {
            SportsViewModel(services.fixtures, services.follows, container.core.fixtureBoard, container.core.clock)
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(SportsTab.LiveNow) }
    SportsPlace(
        state = state,
        tab = tab,
        onTab = {
            tab = it
            it.window?.let(viewModel::show)
        },
        onFilter = viewModel::filter,
        onOpen = { onGo(Route.Fixture(it.id)) },
        channels = { Browser(Section.Sports, services, corner = null, onGo) },
    )
}

@Composable
internal fun SearchEntry(
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    onGo: (Route) -> Unit,
) {
    val viewModel =
        viewModel(key = "search-${profile.sources}") {
            SearchViewModel(
                services.observeStations,
                services.fixtures,
                services.library,
                container.core.fixtureBoard,
                container.core.clock,
                services.toggleFavorite,
                services.titles,
                services.findByTopic,
                container.core.titleDownloads,
                profile.sources,
                services.guideNow,
                ProgrammeFinder(services.guide, services.observeStations, container.core.clock),
                services.reminders,
            )
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    SearchPlace(
        state = state,
        onSearch = viewModel::search,
        onFixture = { onGo(Route.Fixture(it.id)) },
        onTitle = { onGo(Route.TitlePage(it.key)) },
        onLoadEverything = viewModel::loadEverything,
        onPlay = { onGo(player(ChannelQuery.Search(state.text), it)) },
        onToggleFavorite = viewModel::toggle,
        onProgramme = { found ->
            if (found.onNow) {
                // Zapping goes through the channels found.
                val onNow =
                    state.programmes
                        .filter { it.onNow }
                        .map { it.station.preferred.key }
                        .distinct()
                onGo(player(ChannelQuery.Exactly(onNow), found.station))
            } else {
                viewModel.toggleReminder(found)
            }
        },
    )
}

@Composable
internal fun LibraryEntry(
    services: ProfileServices,
    onGo: (Route) -> Unit,
) {
    val viewModel =
        viewModel(key = "library") {
            LibraryViewModel(
                services.observeStations,
                services.library,
                services.watch,
                services.toggleFavorite,
                services.guideNow,
            )
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lastPlayed by services.lastPlayed.channel.collectAsStateWithLifecycle()
    LibraryPlace(
        state = state,
        lastPlayed = lastPlayed,
        onShelf = viewModel::open,
        onPlay = { onGo(player(state.query, it)) },
        onToggleFavorite = viewModel::toggle,
        onTitle = { onGo(Route.TitlePage(it)) },
        history = HistoryActions(viewModel::forget, viewModel::forget, viewModel::clearHistory),
        onMoveFavorite = viewModel::move,
        myList = MyListActions(viewModel::showOnly, viewModel::nextOrder),
    )
}
