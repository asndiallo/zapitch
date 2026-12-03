package app.zapitch.tv.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.Profile
import app.zapitch.presentation.groups.GroupsViewModel
import app.zapitch.presentation.player.PlayerViewModel
import app.zapitch.presentation.profile.ProfileEditorViewModel
import app.zapitch.presentation.sports.FixtureViewModel
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.player.PlayerScreen
import app.zapitch.tv.ui.groups.GroupsScreen
import app.zapitch.tv.ui.profile.ProfileEditorScreen
import app.zapitch.tv.ui.sports.FixtureScreen

@Composable
fun ProfileNavigation(
    container: AppContainer,
    profile: Profile,
    canSwitch: Boolean,
    startWithGroups: Boolean,
    onSwitchProfile: () -> Unit,
) {
    val services = remember { container.servicesFor(profile.id) }
    val backStack =
        remember {
            mutableStateListOf<Route>(Route.Shell).apply { if (startWithGroups) add(Route.Groups) }
        }
    val goBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }

    NavDisplay(
        backStack = backStack,
        onBack = { goBack() },
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
        // No animation: overlapping screens would fight over remote focus.
        transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
        popTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
        predictivePopTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
        entryProvider =
            entryProvider {
                entry<Route.Shell> {
                    ShellRoute(
                        container = container,
                        services = services,
                        profile = profile,
                        inFront = backStack.lastOrNull() == Route.Shell,
                        canSwitch = canSwitch,
                        onSwitchProfile = onSwitchProfile,
                        onGo = { backStack.add(it) },
                    )
                }
                entry<Route.Groups> {
                    val viewModel = viewModel { GroupsViewModel(services.groups, container.sources) }
                    val sections by viewModel.sections.collectAsStateWithLifecycle()
                    GroupsScreen(sections, viewModel::toggle, viewModel::showAll, onDone = { goBack() })
                }
                entry<Route.AddSource> {
                    SignInRoute(container, profile.id, onDone = {
                        goBack()
                        backStack.add(Route.Groups)
                    })
                }
                entry<Route.EditSource> { route -> EditSourceEntry(route, container, onDone = { goBack() }) }
                entry<Route.EditProfile> { route ->
                    val viewModel =
                        viewModel { ProfileEditorViewModel(route.id, container.profiles, container.sources) }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(state.finished) { if (state.finished) goBack() }
                    if (state.loaded) {
                        ProfileEditorScreen(
                            state = state,
                            onRename = viewModel::rename,
                            onNextColor = viewModel::nextColor,
                            onToggleSource = viewModel::toggle,
                            onSave = viewModel::save,
                            onRemove = viewModel::requestRemove,
                        )
                    }
                }
                entry<Route.Fixture> { route ->
                    val viewModel = viewModel { FixtureViewModel(route.id, services.fixtures, services.follows) }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    FixtureScreen(
                        state = state,
                        onPlay = { channel ->
                            val all =
                                state.fixture
                                    ?.channels
                                    .orEmpty()
                                    .map { it.key }
                            backStack.add(Route.Player(ChannelQuery.Exactly(all), channel.key))
                        },
                        onToggleTeam = viewModel::toggle,
                    )
                }
                entry<Route.TitlePage> { route -> TitleEntry(route, container, services, onGo = { backStack.add(it) }) }
                entry<Route.TitleSearch> { route ->
                    TitleSearchEntry(route, container, services, profile, onGo = { backStack.add(it) })
                }
                entry<Route.Watch> { route -> WatchEntry(route, container, services, onExit = { goBack() }) }
                entry<Route.CatchUp> { route -> CatchUpEntry(route, container, onGo = { backStack.add(it) }) }
                entry<Route.Recording> { route -> RecordingEntry(route, container, onExit = { goBack() }) }
                entry<Route.Player> { route ->
                    val viewModel =
                        viewModel {
                            PlayerViewModel(
                                route.query,
                                route.channel,
                                services.observeStations,
                                services.library,
                                container.vault,
                                container.streamLocator,
                                container.playbackSettings,
                                services.lastPlayed,
                                container.clock,
                                services.toggleFavorite,
                                services.guideNow,
                            )
                        }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    PlayerScreen(
                        state = state,
                        onNext = viewModel::next,
                        onPrevious = viewModel::previous,
                        onLastChannel = viewModel::backToLast,
                        onQuality = viewModel::chooseQuality,
                        onToggleFavorite = viewModel::toggleFavorite,
                        channels = viewModel.channels,
                        onChoose = viewModel::choose,
                        onToggleFavoriteOf = viewModel::toggleFavorite,
                        onCatchUp = { station, channel -> backStack.add(Route.CatchUp(station.name, channel)) },
                        onReload = viewModel::reload,
                        onFailed = viewModel::onFailed,
                    )
                }
            },
    )
}
