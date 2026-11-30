package app.zapitch.presentation.sports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.port.FollowStore
import app.zapitch.domain.sports.TeamNames
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

public data class TeamChoice(
    val name: String,
    val followed: Boolean,
)

public data class FixtureUiState(
    val fixture: Fixture? = null,
    val teams: List<TeamChoice> = emptyList(),
)

/** One event, where to watch it, and whether to follow its teams. */
public class FixtureViewModel(
    private val fixtureId: String,
    fixtures: Flow<List<Fixture>>,
    private val follows: FollowStore,
) : ViewModel() {
    public val state: StateFlow<FixtureUiState> =
        combine(fixtures, follows.follows()) { all, followed ->
            val fixture = all.firstOrNull { it.id == fixtureId }
            FixtureUiState(
                fixture = fixture,
                teams =
                    fixture?.teams.orEmpty().map { team ->
                        TeamChoice(team, followed.teams.any { TeamNames.same(it, team) })
                    },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, FixtureUiState())

    /** A team may have been followed under another spelling, so unfollowing removes every match. */
    public fun toggle(team: TeamChoice) {
        viewModelScope.launch {
            if (team.followed) {
                follows
                    .follows()
                    .first()
                    .teams
                    .filter { TeamNames.same(it, team.name) }
                    .forEach { follows.setTeam(it, false) }
            } else {
                follows.setTeam(team.name, true)
            }
        }
    }
}
