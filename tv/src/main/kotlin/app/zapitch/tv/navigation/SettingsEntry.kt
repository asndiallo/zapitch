package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.core.ProfileServices
import app.zapitch.domain.model.LockedAction
import app.zapitch.domain.model.Profile
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.groups.GroupsViewModel
import app.zapitch.presentation.lock.LockGate
import app.zapitch.presentation.profile.RemovedProfilesViewModel
import app.zapitch.presentation.source.SourceEditorViewModel
import app.zapitch.presentation.source.SourcesViewModel
import app.zapitch.presentation.sports.FollowsViewModel
import app.zapitch.presentation.sync.PairViewModel
import app.zapitch.presentation.sync.PairedDevicesViewModel
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.player.offersOtherRefreshRates
import app.zapitch.tv.ui.groups.GroupsPane
import app.zapitch.tv.ui.profile.ProfilesPane
import app.zapitch.tv.ui.settings.AboutPane
import app.zapitch.tv.ui.settings.PlaybackPane
import app.zapitch.tv.ui.settings.SettingsPlace
import app.zapitch.tv.ui.settings.SettingsTopic
import app.zapitch.tv.ui.source.SourceEditorScreen
import app.zapitch.tv.ui.source.SourcesPane
import app.zapitch.tv.ui.sports.FollowsPane
import app.zapitch.tv.ui.sync.DevicesPane

@Composable
internal fun SettingsEntry(
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    gate: LockGate,
    topic: SettingsTopic,
    onTopic: (SettingsTopic) -> Unit,
    onGo: (Route) -> Unit,
) {
    SettingsPlace(topic, onTopic) { shown ->
        when (shown) {
            SettingsTopic.Profiles -> Profiles(container, profile, gate, onGo)
            SettingsTopic.Sources -> Sources(container, onGo)
            SettingsTopic.Countries -> Countries(container, services)
            SettingsTopic.Follows -> Follows(services)
            SettingsTopic.Playback -> Playback(container)
            SettingsTopic.Devices -> Devices(container, onGo)
            SettingsTopic.About -> About(container)
        }
    }
}

@Composable
private fun Profiles(
    container: AppContainer,
    watching: Profile,
    gate: LockGate,
    onGo: (Route) -> Unit,
) {
    val profiles by remember { container.core.profiles.profiles() }.collectAsStateWithLifecycle(emptyList())
    val removed = container.removedProfiles()
    val choices by removed.choices.collectAsStateWithLifecycle()
    ProfilesPane(
        profiles = profiles,
        onEdit = { edited -> gate.run(LockedAction.Edit(edited, watching.id)) { onGo(Route.EditProfile(edited.id)) } },
        onAdd = { onGo(Route.EditProfile(null)) },
        removed = choices,
        onBringBack = { removed.bringBack(it.id) },
    )
}

@Composable
internal fun AppContainer.removedProfiles() =
    viewModel(key = "removed-profiles") { RemovedProfilesViewModel(core.removedProfiles, core.clock) }

@Composable
private fun Sources(
    container: AppContainer,
    onGo: (Route) -> Unit,
) {
    val viewModel =
        viewModel(key = "sources") {
            SourcesViewModel(container.core.sources, container.core.refreshSource, container.core.removeSource)
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    SourcesPane(
        state = state,
        synced = container.isSynced(),
        onAdd = { onGo(Route.AddSource) },
        onEdit = { onGo(Route.EditSource(it)) },
        onRefresh = viewModel::refresh,
        onRemove = viewModel::requestRemove,
    )
}

@Composable
internal fun EditSourceEntry(
    route: Route.EditSource,
    container: AppContainer,
    onDone: () -> Unit,
) {
    val viewModel =
        viewModel {
            SourceEditorViewModel(
                route.id,
                container.core.sources,
                container.core.editSource,
                container.core.guideAddresses,
            ) {
                container.core.guideDownloads.start(setOf(route.id))
            }
        }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.operation) { if (state.operation == Operation.Done) onDone() }
    if (state.loaded) {
        SourceEditorScreen(
            state = state,
            onRename = viewModel::rename,
            onReaddress = viewModel::readdress,
            onAddGuide = viewModel::addGuide,
            onRemoveGuide = viewModel::removeGuide,
            onSave = viewModel::save,
        )
    }
}

@Composable
private fun Countries(
    container: AppContainer,
    services: ProfileServices,
) {
    val viewModel = viewModel(key = "countries") { GroupsViewModel(services.groups, container.core.sources) }
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    GroupsPane(sections, viewModel::toggle, viewModel::showAll)
}

@Composable
private fun Follows(services: ProfileServices) {
    val viewModel = viewModel(key = "follows") { FollowsViewModel(services.follows) }
    val follows by viewModel.follows.collectAsStateWithLifecycle()
    FollowsPane(follows, viewModel::addTeam, viewModel::removeTeam, viewModel::toggle)
}

@Composable
private fun Devices(
    container: AppContainer,
    onGo: (Route) -> Unit,
) {
    val pairing = viewModel(key = "pairing-device") { PairViewModel(container.pairHost) }
    val paired = viewModel(key = "paired-devices") { PairedDevicesViewModel(container.core.pairedDevices) }
    val state by pairing.state.collectAsStateWithLifecycle()
    val devices by paired.devices.collectAsStateWithLifecycle()
    // No device can pair with this TV once this is left.
    LifecycleStartEffect(Unit) { onStopOrDispose { pairing.stop() } }
    DevicesPane(
        state = state,
        devices = devices,
        onStart = pairing::start,
        onConfirm = pairing::confirm,
        onStop = pairing::stop,
        onRemove = paired::remove,
        onBackup = { onGo(Route.Backup) },
        onRestore = { onGo(Route.Restore) },
    )
}

@Composable
private fun About(container: AppContainer) {
    val updates = container.updates
    val update = updates?.state?.collectAsStateWithLifecycle()
    AboutPane(
        version = container.version,
        update = update?.value,
        onToggleAutomatic = { updates?.toggleAutomatic() },
        onCheck = { updates?.checkNow() },
        onUpdate = { updates?.install() },
    )
}

@Composable
private fun Playback(container: AppContainer) {
    val viewModel = container.playbackSettings()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val context = LocalContext.current
    PlaybackPane(
        playback = playback,
        onBuffering = viewModel::nextBuffering,
        onLivePause = viewModel::nextLivePause,
        onFormat = viewModel::nextFormat,
        onGroupQualities = viewModel::toggleGroupQualities,
        onGuideDownload = viewModel::nextGuideDownload,
        onAutoplayNext = viewModel::toggleAutoplayNext,
        onPicture = viewModel::nextPicture,
        onMatchFrameRate = viewModel::toggleMatchFrameRate,
        onWhileBrowsing = viewModel::nextWhileBrowsing,
        canMatchFrameRate = remember(context) { context.offersOtherRefreshRates() },
        onHomeScreenRow = viewModel::toggleHomeScreenRow,
        hasHomeScreenRow = container.hasHomeScreenRow,
    )
}
