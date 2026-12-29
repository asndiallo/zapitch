package app.zapitch.tv.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.zapitch.core.Core
import app.zapitch.core.ProfileServices
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.LockedAction
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.Reminder
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.model.WhileBrowsing
import app.zapitch.presentation.groups.GroupsViewModel
import app.zapitch.presentation.lock.LockGate
import app.zapitch.presentation.player.PlayerViewModel
import app.zapitch.presentation.profile.ProfileEditorViewModel
import app.zapitch.presentation.reminder.ReminderViewModel
import app.zapitch.presentation.sports.FixtureViewModel
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.player.PlayerScreen
import app.zapitch.tv.ui.groups.GroupsScreen
import app.zapitch.tv.ui.profile.ProfileEditorScreen
import app.zapitch.tv.ui.reminder.ReminderBanner
import app.zapitch.tv.ui.sports.FixtureScreen
import app.zapitch.tv.ui.theme.fadeIn

@Composable
fun ProfileNavigation(
    container: AppContainer,
    profile: Profile,
    canSwitch: Boolean,
    startWithGroups: Boolean,
    onSwitchProfile: () -> Unit,
) {
    val services = remember { container.core.servicesFor(profile.id) }
    val backStack =
        remember {
            mutableStateListOf<Route>(Route.Shell).apply { if (startWithGroups) add(Route.Groups) }
        }
    val visits = remember { LiveVisits(backStack) { container.core.livePlayer(services, it) } }
    val goBack = {
        if (backStack.lastOrNull() is Route.Player) {
            visits.leave(keep = container.core.playbackSettings.settings.value.whileBrowsing != WhileBrowsing.Off)
        } else if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }
    val gate = remember { LockGate() }

    // Another device can remove a source while this one plays it, and its login must not be used after that.
    LaunchedEffect(profile.sources) { backStack.leaveAllBut(profile.sources) }

    val asked by container.askedToWatch.link.collectAsStateWithLifecycle()
    LaunchedEffect(asked) {
        val link = asked?.takeIf { it.profile == profile.id } ?: return@LaunchedEffect
        container.askedToWatch.done()
        if (link.playable.title.source in profile.sources) {
            visits.stopCorner()
            backStack.goOnWith(link.playable)
        }
    }

    // Whatever opens from Live TV takes the connection, or the place, of the channel beside it.
    LaunchedEffect(backStack.lastOrNull()) { if (backStack.lastOrNull() != Route.Shell) visits.stopCorner() }
    LivePlayback(visits, profile, onGone = {
        visits.stopCorner()
        backStack.remove(it)
    })

    Box(Modifier.fillMaxSize()) {
        ProfileScreens(container, services, profile, canSwitch, onSwitchProfile, backStack, visits, goBack, gate)
        Reminders(container, services, profile, onWatch = { backStack.watch(reminded(it)) })
        SleepTimerEnd(container, onStop = {
            visits.stopCorner()
            backStack.stopPlaying()
        })
        val asking by gate.asking.collectAsStateWithLifecycle()
        asking?.let { owner ->
            key(owner.id) {
                PinEntry(container, owner, onUnlocked = gate::unlocked, onCancel = gate::cancel, overScreen = true)
            }
        }
    }
}

private fun Core.livePlayer(
    services: ProfileServices,
    route: Route.Player,
) = PlayerViewModel(
    route.query,
    route.channel,
    services.observeStations,
    services.library,
    vault,
    streamLocator,
    playbackSettings,
    services.lastPlayed,
    clock,
    services.toggleFavorite,
    services.guideNow,
)

/** In place of a channel being watched, rather than on top of it, so Back leads where the user came from. */
internal fun MutableList<Route>.watch(player: Route.Player) {
    if (lastOrNull() is Route.Player) removeAt(lastIndex)
    add(player)
}

/** In place of whatever plays. What's being watched already stays as it is, at its place. */
internal fun MutableList<Route>.goOnWith(playable: PlayableKey) {
    if ((lastOrNull() as? Route.Watch)?.playable == playable) return
    stopPlaying()
    add(Route.Watch(playable))
}

/** Closes what came from any other source. */
internal fun MutableList<Route>.leaveAllBut(sources: Set<SourceId>) {
    removeAll { route -> route.source?.let { it !in sources } == true }
}

@Composable
private fun Reminders(
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    onWatch: (Reminder) -> Unit,
) {
    val viewModel =
        viewModel(key = "reminders-${profile.id.value}") { ReminderViewModel(services.reminders, container.core.clock) }
    val due by viewModel.due.collectAsStateWithLifecycle()
    due?.let {
        ReminderBanner(
            it,
            nowMillis = container.core.clock.epochMillis(),
            onWatch = { reminder ->
                viewModel.answer(reminder)
                onWatch(reminder)
            },
            onDismiss = viewModel::answer,
        )
    }
}

private fun fadingIn() = NavEntryDecorator<Route> { entry -> Box(Modifier.fillMaxSize().fadeIn()) { entry.Content() } }

@Composable
private fun ProfileScreens(
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    canSwitch: Boolean,
    onSwitchProfile: () -> Unit,
    backStack: SnapshotStateList<Route>,
    visits: LiveVisits,
    goBack: () -> Unit,
    gate: LockGate,
) {
    NavDisplay(
        backStack = backStack,
        onBack = { goBack() },
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
                remember { fadingIn() },
            ),
        // The next screen fades in once the last is gone: overlapping, they would fight over remote focus.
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
                        gate = gate,
                        visits = visits,
                        onGo = { backStack.add(it) },
                    )
                }
                entry<Route.Groups> {
                    val viewModel = viewModel { GroupsViewModel(services.groups, container.core.sources) }
                    val sections by viewModel.sections.collectAsStateWithLifecycle()
                    GroupsScreen(sections, viewModel::toggle, viewModel::showAll, onDone = { goBack() })
                }
                entry<Route.AddSource> {
                    SignInRoute(container, profile.id, onDone = {
                        goBack()
                        backStack.add(Route.Groups)
                    })
                }
                entry<Route.Backup> { BackupEntry(container, onDone = { goBack() }) }
                entry<Route.Restore> { RestoreEntry(container, onDone = { goBack() }, profile.id, gate) }
                entry<Route.EditSource> { route -> EditSourceEntry(route, container, onDone = { goBack() }) }
                entry<Route.EditProfile> { route ->
                    val viewModel =
                        viewModel {
                            ProfileEditorViewModel(
                                route.id,
                                container.core.profiles,
                                container.core.sources,
                                container.core.changePin,
                            )
                        }
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(state.finished) { if (state.finished) goBack() }
                    if (state.loaded) {
                        ProfileEditorScreen(
                            state = state,
                            synced = container.isSynced(),
                            onRename = viewModel::rename,
                            onNextColor = viewModel::nextColor,
                            onToggleSource = viewModel::toggle,
                            onToggleKids = viewModel::toggleKids,
                            onChoosePin = viewModel::choosePin,
                            onRemovePin = viewModel::removePin,
                            onPinDigit = viewModel::pinDigit,
                            onPinDelete = viewModel::pinDelete,
                            onCancelPin = viewModel::cancelPin,
                            onSave = viewModel::save,
                            onRemove = viewModel::requestRemove,
                            onKeep = viewModel::cancelRemove,
                            onConfirmRemove = {
                                // The PIN's own screen takes the question's place.
                                viewModel.cancelRemove()
                                state.profile?.let { gate.run(LockedAction.Remove(it), viewModel::remove) }
                            },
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
                entry<Route.Watch> { route ->
                    WatchEntry(route, container, services, onExit = { goBack() }, onTitle = {
                        goBack()
                        backStack.add(Route.TitlePage(it.key))
                    })
                }
                entry<Route.CatchUp> { route -> CatchUpEntry(route, container, onGo = { backStack.add(it) }) }
                entry<Route.Recording> { route -> RecordingEntry(route, container, onExit = { goBack() }) }
                entry<Route.Player> { route ->
                    val visit = remember(route) { visits.of(route) }
                    val viewModel = visit.viewModel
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
                        player = visit.player,
                        videoOptions = container.video(),
                        sleep = container.sleep(),
                        onTune = viewModel::tune,
                        strip = viewModel.strip,
                        onChooseAmong = viewModel::choose,
                    )
                }
            },
    )
}
