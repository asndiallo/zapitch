package app.zapitch.presentation.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.ProfileColor
import app.zapitch.domain.model.SharedId
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.RemovedProfiles
import app.zapitch.domain.usecase.ForgetRemovedProfiles
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One that can be brought back for [daysLeft] more days. */
public data class RemovedChoice(
    val id: SharedId,
    val name: String,
    val color: ProfileColor,
    val daysLeft: Int,
)

public class RemovedProfilesViewModel(
    private val removed: RemovedProfiles,
    clock: Clock,
) : ViewModel() {
    public val choices: StateFlow<List<RemovedChoice>> =
        removed
            .all()
            .map { all ->
                val now = clock.epochMillis()
                all.mapNotNull { profile ->
                    ForgetRemovedProfiles
                        .daysLeft(profile.removedAtEpochMillis, now)
                        .takeIf { it > 0 }
                        ?.let { RemovedChoice(profile.id, profile.name, profile.color, it) }
                }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var busy = false

    /** Once at a time, so a second press doesn't start over. */
    public fun bringBack(id: SharedId) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                removed.bringBack(id)
            } finally {
                busy = false
            }
        }
    }
}
