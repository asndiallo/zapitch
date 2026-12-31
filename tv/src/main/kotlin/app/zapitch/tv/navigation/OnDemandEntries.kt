package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.core.ProfileServices
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleCategory
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.presentation.ondemand.TitleBrowserViewModel
import app.zapitch.presentation.ondemand.TitleRowsViewModel
import app.zapitch.presentation.ondemand.TitleSearchViewModel
import app.zapitch.presentation.ondemand.TitleViewModel
import app.zapitch.presentation.ondemand.WatchNextViewModel
import app.zapitch.presentation.ondemand.WatchViewModel
import app.zapitch.tv.R
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.player.ondemand.WatchScreen
import app.zapitch.tv.ui.ondemand.TitleBrowser
import app.zapitch.tv.ui.ondemand.TitlePlace
import app.zapitch.tv.ui.ondemand.TitleRows
import app.zapitch.tv.ui.ondemand.TitleRowsActions
import app.zapitch.tv.ui.ondemand.TitleScreen
import app.zapitch.tv.ui.ondemand.TitleSearchScreen
import app.zapitch.tv.ui.ondemand.WatchNextScreen

@Composable
internal fun TitlePlaceEntry(
    kind: TitleKind,
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    onGo: (Route) -> Unit,
) {
    // Where the list of every category should open.
    var opening by remember { mutableStateOf<TitleCategory?>(null) }
    TitlePlace(
        rows = { open ->
            TitleRowsEntry(kind, container, services, profile, onGo) {
                opening = it
                open(it)
            }
        },
        everything = {
            TitleBrowserEntry(kind, opening, onOpened = { opening = null }, container, services, profile, onGo)
        },
    )
}

@Composable
private fun TitleRowsEntry(
    kind: TitleKind,
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    onGo: (Route) -> Unit,
    onCategories: (TitleCategory?) -> Unit,
) {
    val viewModel =
        viewModel(key = "rows-$kind-${profile.sources}") {
            TitleRowsViewModel(
                kind,
                profile.sources,
                services.titles,
                container.core.loadTitles,
                container.core.titleDetails,
                container.core.clock,
                services.suggest,
            )
        }
    LaunchedEffect(viewModel) { viewModel.open() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val look by viewModel.look.collectAsStateWithLifecycle()
    TitleRows(
        kind,
        state,
        look,
        TitleRowsActions(
            onGroup = viewModel::openGroup,
            onOpen = { onGo(Route.TitlePage(it.key)) },
            onSearch = { onGo(Route.TitleSearch(kind, category = null)) },
            onCategories = onCategories,
            onReach = viewModel::reach,
            onLook = viewModel::look,
        ),
    )
}

@Composable
private fun TitleBrowserEntry(
    kind: TitleKind,
    opening: TitleCategory?,
    onOpened: () -> Unit,
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    onGo: (Route) -> Unit,
) {
    val viewModel =
        viewModel(key = "titles-$kind-${profile.sources}") {
            TitleBrowserViewModel(kind, profile.sources, services.titles, container.core.loadTitles)
        }
    LaunchedEffect(opening) {
        opening?.let(viewModel::openCategory)
        onOpened()
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    TitleBrowser(
        title = stringResource(if (kind == TitleKind.Movie) R.string.movies else R.string.shows),
        state = state,
        onGroup = viewModel::openGroup,
        onCategory = viewModel::openCategory,
        onOpen = { onGo(Route.TitlePage(it.key)) },
        onSearch = { onGo(Route.TitleSearch(kind, it)) },
    )
}

@Composable
internal fun TitleSearchEntry(
    route: Route.TitleSearch,
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    onGo: (Route) -> Unit,
) {
    val category = route.category
    val viewModel =
        viewModel {
            TitleSearchViewModel(
                route.kind,
                category?.key,
                profile.sources,
                services.titles,
                services.findByTopic,
                container.core.titleDownloads,
            )
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    TitleSearchScreen(
        kind = route.kind,
        category = category?.let { GroupPrefix.remove(it.name, it.group) },
        state = state,
        onSearch = viewModel::search,
        onScope = viewModel::searchIn,
        onDownload = viewModel::download,
        onOpen = { onGo(Route.TitlePage(it.key)) },
    )
}

@Composable
internal fun TitleEntry(
    route: Route.TitlePage,
    container: AppContainer,
    services: ProfileServices,
    onGo: (Route) -> Unit,
) {
    val viewModel =
        viewModel {
            TitleViewModel(
                route.key,
                services.titles,
                container.core.titleDetails,
                services.findSimilar,
                services.watch,
                container.core.clock,
            )
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    TitleScreen(
        state = state,
        onPlay = { episode, fromBeginning ->
            onGo(Route.Watch(PlayableKey(route.key, episode?.id), fromBeginning))
        },
        onToggleMyList = viewModel::toggleMyList,
        onForget = viewModel::removeFromHistory,
        onSeason = viewModel::openSeason,
        onRetry = viewModel::load,
        onTitle = { onGo(Route.TitlePage(it.key)) },
    )
}

@Composable
internal fun WatchEntry(
    route: Route.Watch,
    container: AppContainer,
    services: ProfileServices,
    onExit: () -> Unit,
    /** Another title was chosen after this one, which it takes the place of. */
    onTitle: (Title) -> Unit,
) {
    val viewModel =
        viewModel {
            WatchViewModel(
                route.playable,
                route.fromBeginning,
                services.titles,
                container.core.titleDetails,
                services.watch,
                container.core.vault,
                container.core.onDemand,
                container.core.clock,
                container.core.playbackSettings,
                container.core.scope,
            )
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Leaving the player's screen closes its stream. With episodes left, the show's page is where to go on.
    if (state.finished && state.next == null) {
        WatchNextEntry(route.playable.title, container, services, onTitle, onExit)
        return
    }
    WatchScreen(
        state = state,
        onProgress = viewModel::onProgress,
        onEnded = viewModel::onEnded,
        onNext = { viewModel.next() },
        onReload = viewModel::reload,
        onExit = onExit,
        videoOptions = container.video(),
        sleep = container.sleep(),
        onEpisode = viewModel::play,
    )
}

@Composable
private fun WatchNextEntry(
    ended: TitleKey,
    container: AppContainer,
    services: ProfileServices,
    onTitle: (Title) -> Unit,
    onClose: () -> Unit,
) {
    val viewModel =
        viewModel { WatchNextViewModel(ended, services.titles, container.core.titleDetails, services.suggest) }
    val titles by viewModel.titles.collectAsStateWithLifecycle()
    val look by viewModel.look.collectAsStateWithLifecycle()
    val found = titles ?: return
    if (found.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
    } else {
        WatchNextScreen(found, look, viewModel::look, onTitle, onClose)
    }
}
