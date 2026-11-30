package app.zapitch.presentation

import app.zapitch.domain.model.EventTime
import app.zapitch.domain.model.Fixture
import app.zapitch.domain.model.FixtureWindow
import app.zapitch.domain.model.Follows
import app.zapitch.domain.model.Sport
import app.zapitch.domain.model.TimePrecision
import app.zapitch.domain.sports.FixtureBoard
import app.zapitch.presentation.sports.FixtureFilter
import app.zapitch.presentation.sports.FixtureViewModel
import app.zapitch.presentation.sports.FollowsViewModel
import app.zapitch.presentation.sports.SportsViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

internal class SportsViewModelTest : ViewModelTest() {
    private var now = 1_795_975_200_000L
    private val follows = FakeFollows()
    private val fixtures =
        MutableStateFlow(
            listOf(
                fixture("1", "Leeds", "Everton", -30, Sport.Soccer),
                fixture("2", "Arsenal", "Chelsea", -10, Sport.Soccer),
                fixture("3", "Bulls", "Heat", 30, Sport.Basketball),
                fixture("4", "Jets", "Bills", -20, Sport.AmericanFootball),
                fixture("5", "Leeds", "Villa", 60 * 48, Sport.Soccer),
            ),
        )

    private fun fixture(
        id: String,
        home: String,
        away: String,
        inMinutes: Int,
        sport: Sport,
    ) = Fixture(
        id,
        "$home – $away",
        listOf(home, away),
        sport,
        EventTime(now + inMinutes * 60_000L, TimePrecision.Exact),
        listOf(testChannel(id.toLong())),
    )

    private fun TestScope.started(): SportsViewModel {
        val viewModel = SportsViewModel(fixtures, follows, FixtureBoard(TimeZone.UTC)) { now }
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        return viewModel
    }

    private fun SportsViewModel.ids() = state.value.rows.map { it.fixture.id }

    @Test
    fun startsWithEverythingOnNowInStartOrder() =
        test {
            val viewModel = started()
            assertEquals(listOf("1", "2", "4"), viewModel.ids().sorted())
            assertEquals(
                mapOf(FixtureWindow.LiveNow to 3, FixtureWindow.Today to 1, FixtureWindow.Upcoming to 1),
                viewModel.state.value.counts,
            )
            assertEquals(FixtureFilter.All, viewModel.state.value.filter)
        }

    @Test
    fun fixturesMoveAsTimePasses() =
        test {
            val viewModel = started()
            now += 25 * 60_000
            advanceTimeBy(60_001)
            assertEquals(4, viewModel.state.value.counts[FixtureWindow.LiveNow])
        }

    @Test
    fun followingChangesTheDefaultAndPutsTeamsFirst() =
        test {
            val viewModel = started()
            follows.state.value = Follows(teams = setOf("Arsenal"), sports = setOf(Sport.AmericanFootball))
            runCurrent()
            assertEquals(FixtureFilter.ForYou, viewModel.state.value.filter)
            assertEquals(listOf("2", "4"), viewModel.ids())
            assertEquals(
                listOf(true, false),
                viewModel.state.value.rows
                    .map { it.followed },
            )
            viewModel.filter(FixtureFilter.All)
            runCurrent()
            assertEquals("2", viewModel.ids().first())
        }

    @Test
    fun aFilterThatDoesNotApplyFallsBack() =
        test {
            val viewModel = started()
            viewModel.filter(FixtureFilter.OfSport(Sport.AmericanFootball))
            runCurrent()
            assertEquals(listOf("4"), viewModel.ids())
            viewModel.show(FixtureWindow.Today)
            runCurrent()
            assertEquals(listOf("3"), viewModel.ids())
            assertEquals(FixtureFilter.All, viewModel.state.value.filter)
        }

    @Test
    fun teamsToggleWhateverTheirSpelling() =
        test {
            follows.state.value = Follows(teams = setOf("Arsenal FC"))
            val viewModel = FixtureViewModel("2", fixtures, follows)
            runCurrent()
            assertEquals(
                listOf(true, false),
                viewModel.state.value.teams
                    .map { it.followed },
            )
            viewModel.state.value.teams
                .forEach(viewModel::toggle)
            runCurrent()
            assertEquals(setOf("Chelsea"), follows.state.value.teams)
        }

    @Test
    fun followsCanBeEditedByHand() =
        test {
            val viewModel = FollowsViewModel(follows)
            viewModel.addTeam("  ")
            viewModel.addTeam(" Lakers ")
            viewModel.toggle(Sport.Basketball)
            runCurrent()
            assertEquals(Follows(setOf("Lakers"), setOf(Sport.Basketball)), viewModel.follows.value)
            viewModel.removeTeam("Lakers")
            viewModel.toggle(Sport.Basketball)
            runCurrent()
            assertEquals(true, viewModel.follows.value.isEmpty)
        }
}
