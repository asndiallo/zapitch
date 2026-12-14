package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zapitch.core.ProfileServices
import app.zapitch.domain.model.LockedAction
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.TitleKind
import app.zapitch.presentation.lock.LockGate
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.ui.settings.SettingsTopic
import app.zapitch.tv.ui.shell.Place
import app.zapitch.tv.ui.shell.ShellScreen
import app.zapitch.tv.ui.update.UpdateCard

@Composable
fun ShellRoute(
    container: AppContainer,
    services: ProfileServices,
    profile: Profile,
    inFront: Boolean,
    canSwitch: Boolean,
    onSwitchProfile: () -> Unit,
    gate: LockGate,
    onGo: (Route) -> Unit,
) {
    var place by rememberSaveable { mutableStateOf(Place.Home) }
    var topic by rememberSaveable { mutableStateOf(SettingsTopic.Profiles) }
    val goTo = { target: Place ->
        if (target == Place.Settings && place != Place.Settings) {
            gate.run(LockedAction.OpenSettings(profile)) { place = target }
        } else {
            place = target
        }
    }
    val openSettings = { target: SettingsTopic ->
        topic = target
        goTo(Place.Settings)
    }
    // Nothing plays while this is in front.
    LaunchedEffect(inFront, profile.sources) {
        if (inFront) {
            container.updates?.checkIfDue()
            // At first, and again as another device brings a source or a new login. A guide waits for its channels.
            container.core.refreshSources.unloaded(profile.sources).collect {
                if (it.isNotEmpty()) container.core.channelDownloads.startIfDue(it)
                container.core.guideDownloads.startIfDue(profile.sources)
            }
        }
    }
    container.updates?.let { updates ->
        val update by updates.state.collectAsStateWithLifecycle()
        if (inFront && update.offered) UpdateCard(update, updates::install, updates::later)
    }
    ShellScreen(
        place = place,
        profile = profile,
        inFront = inFront,
        onPlace = goTo,
        onProfile = {
            if (canSwitch) {
                gate.run(
                    LockedAction.Leave(profile),
                    onSwitchProfile,
                )
            } else {
                openSettings(SettingsTopic.Profiles)
            }
        },
    ) { shown ->
        when (shown) {
            Place.Search -> {
                SearchEntry(container, services, profile, onGo)
            }

            Place.Home -> {
                HomeEntry(
                    container,
                    services,
                    profile,
                    onGo,
                    onBrowse = { place = Place.LiveTv },
                    onFollow = { openSettings(SettingsTopic.Follows) },
                )
            }

            Place.LiveTv -> {
                LiveTvEntry(services, onGo)
            }

            Place.Guide -> {
                GuideEntry(container, services, profile, onGo)
            }

            Place.Sports -> {
                SportsEntry(container, services, onGo)
            }

            Place.Movies -> {
                TitleBrowserEntry(TitleKind.Movie, container, services, profile, onGo)
            }

            Place.Shows -> {
                TitleBrowserEntry(TitleKind.Show, container, services, profile, onGo)
            }

            Place.Library -> {
                LibraryEntry(services, onGo)
            }

            Place.Settings -> {
                SettingsEntry(container, services, profile, gate, topic, onTopic = { topic = it }, onGo)
            }
        }
    }
}
