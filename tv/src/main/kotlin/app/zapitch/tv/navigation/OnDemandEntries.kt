package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.core.ProfileServices
import app.zapitch.domain.catalog.GroupPrefix
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.usecase.FindSimilarTitles
import app.zapitch.presentation.ondemand.TitleBrowserViewModel
import app.zapitch.presentation.ondemand.TitleSearchViewModel
import app.zapitch.presentation.ondemand.TitleViewModel
import app.zapitch.presentation.ondemand.WatchViewModel
import app.zapitch.tv.R
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.player.ondemand.WatchScreen
import app.zapitch.tv.ui.ondemand.TitleBrowser
import app.zapitch.tv.ui.ondemand.TitleScreen
import app.zapitch.tv.ui.ondemand.TitleSearchScreen

@Composable
internal fun TitleBrowserEntry(
    kind: TitleKind,
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    onGo: (Route) -> Unit,
) {
    val viewModel =
        viewModel(key = "titles-$kind-${profile.sources}") {
            TitleBrowserViewModel(kind, profile.sources, services.titles, container.core.loadTitles)
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    TitleBrowser(
        title = stringResource(if (kind == TitleKind.Movie) R.string.movies else R.string.shows),
        state = state,
        onGroup = viewModel::openGroup,
        onCategory = viewModel::openCategory,
        onOpen = { onGo(Route.TitlePage(it.key)) },
        onSearch = { onGo(Route.TitleSearch(it)) },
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
            TitleSearchViewModel(category.key, profile.sources, services.titles, container.core.titleDownloads)
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    TitleSearchScreen(
        kind = category.key.kind,
        category = GroupPrefix.remove(category.name, category.group),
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
                FindSimilarTitles(services.titles),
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
