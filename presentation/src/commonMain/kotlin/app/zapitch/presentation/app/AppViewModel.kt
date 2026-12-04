package app.zapitch.presentation.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.LockedAction
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.port.ProfileStore
import app.zapitch.domain.usecase.ProfileLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public sealed interface AppState {
    public data object Loading : AppState

    public data object FirstRun : AppState

    public data class PickProfile(
        val profiles: List<Profile>,
    ) : AppState

    /** [profile]'s PIN is needed before watching. Without [canCancel], it's the only profile and there's no going back. */
    public data class Unlock(
        val profile: Profile,
        val canCancel: Boolean,
    ) : AppState

    public data class Watching(
        val profile: Profile,
        val canSwitch: Boolean,
    ) : AppState
}

public class AppViewModel(
    profiles: ProfileStore,
    private val active: ActiveProfile,
) : ViewModel() {
    private val picked = MutableStateFlow<ProfileId?>(null)

    public val state: StateFlow<AppState> =
        combine(profiles.profiles(), active.id, picked, ::stateOf)
            .stateIn(viewModelScope, SharingStarted.Eagerly, AppState.Loading)

    init {
        // Someone alone on the TV is already watching, so adding a second profile must not interrupt them.
        viewModelScope.launch {
            state.collect {
                if (it is AppState.Watching) {
                    active.select(it.profile.id)
                    // Once watching, a choice made in the picker is spent: leaving goes back to the picker.
                    picked.value = null
                }
            }
        }
    }

    /** Starts watching at once, or asks for the profile's PIN first. */
    public fun select(profile: ProfileId) {
        picked.value = profile
    }

    /** The PIN asked for in [AppState.Unlock] was right. */
    public fun unlocked(profile: ProfileId) {
        picked.value = null
        active.select(profile)
    }

    public fun cancelUnlock() {
        picked.value = null
    }

    public fun switchProfile(): Unit = active.leave()

    private fun stateOf(
        all: List<Profile>,
        activeId: ProfileId?,
        pickedId: ProfileId?,
    ): AppState {
        if (all.isEmpty()) return AppState.FirstRun
        val canSwitch = all.size > 1
        // A profile just picked comes first, then the one being watched.
        val candidate =
            all.firstOrNull { it.id == pickedId }
                ?: all.firstOrNull { it.id == activeId }?.let { return AppState.Watching(it, canSwitch) }
                ?: all.singleOrNull()
                ?: return AppState.PickProfile(all)
        return if (ProfileLock.pinNeeded(LockedAction.Enter(candidate)) == null) {
            AppState.Watching(candidate, canSwitch)
        } else {
            AppState.Unlock(candidate, canCancel = canSwitch)
        }
    }
}
