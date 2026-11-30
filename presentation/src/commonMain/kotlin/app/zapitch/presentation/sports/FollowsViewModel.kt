package app.zapitch.presentation.sports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.Sport
import app.zapitch.domain.port.FollowStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public class FollowsViewModel(
    private val store: FollowStore,
) : ViewModel() {
    public val follows: StateFlow<Follows> =
        store.follows().stateIn(viewModelScope, SharingStarted.Eagerly, Follows())

    public fun addTeam(name: String) {
        val team = name.trim()
        if (team.isEmpty()) return
        viewModelScope.launch { store.setTeam(team, true) }
    }

    public fun removeTeam(name: String) {
        viewModelScope.launch { store.setTeam(name, false) }
    }

    public fun toggle(sport: Sport) {
        viewModelScope.launch { store.setSport(sport, sport !in follows.value.sports) }
    }
}
