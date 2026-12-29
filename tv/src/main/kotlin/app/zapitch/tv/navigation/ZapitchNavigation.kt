package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.zapitch.presentation.app.AppState
import app.zapitch.presentation.app.AppViewModel
import app.zapitch.tv.di.AppContainer
import app.zapitch.tv.ui.profile.ProfilePickerScreen
import app.zapitch.tv.ui.theme.ScreenFrame

/** Decides between first run, choosing a profile, and watching. Back never crosses between them. */
@Composable
fun ZapitchNavigation(container: AppContainer) {
    val app = viewModel { AppViewModel(container.core.profiles, container.core.activeProfile, container.askedToWatch) }
    val state by app.state.collectAsStateWithLifecycle()
    var justSignedIn by rememberSaveable { mutableStateOf(false) }
    var restoring by rememberSaveable { mutableStateOf(false) }
    var pairing by rememberSaveable { mutableStateOf(false) }

    if (restoring) {
        // Over whatever the new profiles lead to, until the person has read how it went.
        RestoreEntry(container, onDone = { restoring = false })
        return
    }
    when (val current = state) {
        AppState.Loading -> {
            ScreenFrame {}
        }

        AppState.FirstRun -> {
            if (pairing) {
                PairEntry(container, onLeave = { pairing = false })
                return
            }
            SignInRoute(
                container,
                profile = null,
                // Not for a profile that's brought back, here or from another device: it has its countries.
                onSubmit = { justSignedIn = true },
                onBringBack = { justSignedIn = false },
                onPair = {
                    pairing = true
                    justSignedIn = false
                },
                onRestore = {
                    restoring = true
                    // Restored profiles come with their countries, so there's nothing to ask.
                    justSignedIn = false
                },
            )
        }

        is AppState.PickProfile -> {
            ProfilePickerScreen(current.profiles, onPick = app::select)
        }

        is AppState.Unlock -> {
            key(current.profile.id) {
                PinEntry(
                    container,
                    current.profile,
                    onUnlocked = { app.unlocked(current.profile.id) },
                    onCancel = if (current.canCancel) app::cancelUnlock else null,
                    overScreen = false,
                )
            }
        }

        is AppState.Watching -> {
            key(current.profile.id) {
                ProfileNavigation(
                    container = container,
                    profile = current.profile,
                    canSwitch = current.canSwitch,
                    startWithGroups = justSignedIn,
                    onSwitchProfile = app::switchProfile,
                )
                LaunchedEffect(Unit) { justSignedIn = false }
            }
        }
    }
}
