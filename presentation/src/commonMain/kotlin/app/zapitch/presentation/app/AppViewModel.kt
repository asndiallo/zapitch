package app.zapitch.presentation.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.port.ProfileStore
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

    public data class Watching(
        val profile: Profile,
        val canSwitch: Boolean,
    ) : AppState
}

public class AppViewModel(
    profiles: ProfileStore,
    private val active: ActiveProfile,
) : ViewModel() {
    public val state: StateFlow<AppState> =
        combine(profiles.profiles(), active.id, ::stateOf)
            .stateIn(viewModelScope, SharingStarted.Eagerly, AppState.Loading)

    init {
        // Someone alone on the TV is already watching, so adding a second profile must not interrupt them.
        viewModelScope.launch {
            state.collect { if (it is AppState.Watching) active.select(it.profile.id) }
        }
    }

    public fun select(profile: ProfileId): Unit = active.select(profile)

    public fun switchProfile(): Unit = active.leave()

    private fun stateOf(
        all: List<Profile>,
        activeId: ProfileId?,
    ): AppState {
        val watching = all.firstOrNull { it.id == activeId } ?: all.singleOrNull()
        return when {
            all.isEmpty() -> AppState.FirstRun
            watching != null -> AppState.Watching(watching, canSwitch = all.size > 1)
            else -> AppState.PickProfile(all)
        }
    }
}
