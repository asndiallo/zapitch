package app.zapitch.presentation

import app.zapitch.domain.model.ProviderException
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.usecase.GetTitleDetails
import app.zapitch.domain.usecase.LoadTitles
import app.zapitch.presentation.common.Operation
import app.zapitch.presentation.common.UiError
import app.zapitch.presentation.ondemand.TitleRowsViewModel
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

internal class TitleRowsTest : ViewModelTest() {
    private val world = FakeWorld()
    private val titles = FakeTitles().apply { provided = ('A'..'F').map { "$it" to "EN" } + ("X" to "FR") }

    private suspend fun rows(): TitleRowsViewModel {
        world.vault.save(testSource, testAccount)
        return TitleRowsViewModel(
            TitleKind.Movie,
            setOf(testSource),
            titles,
            LoadTitles(titles, titles, world.vault, world.clock),
            GetTitleDetails(titles, world.vault, titles, titles, world.clock),
            world.clock,
            titles.suggest,
        )
    }

    private fun TitleRowsViewModel.names() =
        state.value.rows
            .map { it.category.name }

    @Test
    fun categoriesLoadOnlyAsSomeoneComesNearTheirRow() =
        test {
            val viewModel = rows()
            runCurrent()
            assertEquals(listOf("A", "B", "C"), viewModel.names())
            assertEquals(true, viewModel.state.value.hasMore)
            assertEquals(listOf("categories", "A", "B", "C"), titles.requested)
            viewModel.reach(1)
            runCurrent()
            assertEquals(listOf("A", "B", "C", "D", "E"), viewModel.names())
            viewModel.reach(0)
            viewModel.reach(4)
            runCurrent()
            assertEquals(listOf("A", "B", "C", "D", "E", "F"), viewModel.names())
            assertEquals(false, viewModel.state.value.hasMore)
        }

    @Test
    fun anotherLanguageHasItsOwnRows() =
        test {
            titles.newestIn["FR"] = listOf(testTitle(9))
            val viewModel = rows()
            runCurrent()
            assertEquals(emptyList(), viewModel.state.value.newest)
            viewModel.openGroup("FR")
            runCurrent()
            val state = viewModel.state.value
            assertEquals(listOf("EN", "FR") to "FR", state.groups to state.group)
            assertEquals(listOf("X"), viewModel.names())
            assertEquals(listOf(9L), state.newest.map { it.key.id })
        }

    @Test
    fun nothingShowsAboveARowOnceItIsThere() =
        test {
            titles.listing = 1.seconds
            val viewModel = rows()
            runCurrent()
            advanceTimeBy(2_500)
            titles.newestIn["EN"] = listOf(testTitle(6))
            assertEquals(true, viewModel.state.value.isEmpty, "the first categories may have newer ones")
            titles.newestIn["EN"] = listOf(testTitle(7))
            advanceTimeBy(1_000)
            assertEquals(3, viewModel.state.value.rows.size)
            titles.newestIn["EN"] = listOf(testTitle(8))
            viewModel.reach(2)
            advanceTimeBy(5_000)
            assertEquals(6, viewModel.state.value.rows.size)
            assertEquals(
                listOf(7L),
                viewModel.state.value.newest
                    .map { it.key.id },
            )
        }

    @Test
    fun aSlowProviderDoesNotHoldUpWhatIsStored() =
        test {
            titles.newestIn["EN"] = (1L..20).map { testTitle(it) }
            rows()
            runCurrent()
            world.now += DAY + 1
            titles.requested.clear()
            titles.listing = 30.seconds
            val viewModel = rows()
            runCurrent()
            assertEquals(true, viewModel.state.value.isEmpty)
            advanceTimeBy(2_100)
            assertEquals(listOf("A"), viewModel.names())
            assertEquals(listOf("categories", "A"), titles.requested, "one at a time, and it goes on")
        }

    @Test
    fun aProviderThatDoesNotAnswerIsAskedOnceAndAgainOnTheNextVisit() =
        test {
            val viewModel = rows()
            titles.failure = ProviderException.Unreachable()
            runCurrent()
            assertEquals(Operation.Failed(UiError.Unreachable), viewModel.state.value.loading)
            titles.failure = null
            viewModel.open()
            runCurrent()
            assertEquals(Operation.Done, viewModel.state.value.loading)

            // Its list of categories is known, but none of them loaded.
            titles.titles.value = emptyMap()
            titles.loadedAt.keys.removeAll { it != null }
            titles.requested.clear()
            titles.failure = ProviderException.Unreachable()
            val other = rows()
            runCurrent()
            assertEquals(Operation.Failed(UiError.Unreachable), other.state.value.loading)
            assertEquals(listOf("A"), titles.requested)
        }

    @Test
    fun comingBackKeepsTheRowsForADay() =
        test {
            val viewModel = rows()
            runCurrent()
            titles.requested.clear()
            viewModel.open()
            runCurrent()
            assertEquals(emptyList(), titles.requested)
            world.now += DAY + 1
            viewModel.open()
            runCurrent()
            assertEquals(listOf("categories", "A", "B", "C"), titles.requested)
        }

    @Test
    fun aRowSaysWhetherItsCategoryHasMore() =
        test {
            val viewModel = rows()
            titles.titles.value = mapOf("A" to (1L..30).map { testTitle(it) }, "B" to (1L..20).map { testTitle(it) })
            titles.loadedAt += listOf("A", "B").associateWith { world.now }
            runCurrent()
            assertEquals(
                listOf(20 to true, 20 to false, 1 to false),
                viewModel.state.value.rows
                    .map { it.titles.size to it.hasMore },
            )
        }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
    }
}
