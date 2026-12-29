package app.zapitch.presentation

import app.zapitch.domain.model.ContinueItem
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.Progress
import app.zapitch.domain.model.Suggestion
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.usecase.GetTitleDetails
import app.zapitch.presentation.ondemand.WatchNextViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals

internal class SuggestTitlesTest : ViewModelTest() {
    private val world = FakeWorld()
    private val titles = FakeTitles()
    private val names = listOf("Alpha", "Bravo", "Carol", "Delta", "Echo", "Fox", "Golf", "Hotel", "India", "Juliet")

    /** [from] onwards, each with a name of its own. */
    private fun others(
        from: Int,
        count: Int,
    ): List<Title> =
        (from until from + count).map {
            testTitle(100L + it).copy(name = "${names[it % 10]} ${names[it / 10]}")
        }

    private fun watched(
        id: Long,
        name: String,
        percent: Int = 100,
        kind: TitleKind = TitleKind.Movie,
    ): ContinueItem {
        val title = testTitle(id, kind).copy(name = name)
        titles.titles.value += "seed$id" to listOf(title)
        titles.genres[title.key] = "Horror"
        return ContinueItem(PlayableKey(title.key), name, null, progress = Progress(percent * 60_000L, 6_000_000L))
    }

    private suspend fun rows() = titles.suggest.fromHistory().first()

    private fun List<Suggestion>.because() = map { it.name }

    @Test
    fun whatWasWatchedIsNotSuggestedNorIsATitleTwice() =
        test {
            val all = others(0, 30)
            titles.sameThemes = all + all.first().copy(name = "ALPHA: Alpha")
            titles.watched.value = listOf(watched(1, "One Night"), watched(2, "Two Moons"), watched(3, all[4].name))
            val rows = rows()
            assertEquals(listOf("One Night", "Two Moons"), rows.because())
            val suggested = rows.flatMap { it.titles }.map { it.name }
            assertEquals(29, suggested.size)
            assertEquals(suggested.distinct(), suggested)
            assertEquals(false, all[4].name in suggested)
        }

    @Test
    fun aSeriesComesFirstAndSpeaksOnce() =
        test {
            titles.sameThemes = others(0, 40)
            titles.sameSeries = listOf(testTitle(50).copy(name = "Night 3"), testTitle(51).copy(name = "Night 4"))
            titles.watched.value = listOf(watched(2, "Night 2"), watched(1, "Night"), watched(3, "Other"))
            val rows = rows()
            assertEquals(listOf("Night 2", "Other"), rows.because())
            assertEquals(
                listOf("Night 3", "Night 4"),
                rows
                    .first()
                    .titles
                    .take(2)
                    .map { it.name },
            )
        }

    @Test
    fun aMovieBarelyStartedSaysNothingAndFewSuggestionsMakeNoRow() =
        test {
            titles.sameThemes = others(0, 5)
            titles.watched.value = listOf(watched(1, "One Night"))
            assertEquals(emptyList(), rows())
            titles.sameThemes = others(0, 6)
            assertEquals(1, rows().size)
            titles.watched.value = listOf(watched(1, "One Night", percent = 5))
            assertEquals(emptyList(), rows())
            titles.watched.value = listOf(watched(1, "One Night", percent = 5, kind = TitleKind.Show))
            assertEquals(1, rows().size)
        }

    @Test
    fun savingAPlaceDoesNotWorkThemOutAgain() =
        test {
            titles.sameThemes = others(0, 20)
            titles.watched.value = listOf(watched(1, "One Night", percent = 30))
            val seen = mutableListOf<List<Suggestion>>()
            backgroundScope.launch { titles.suggest.fromHistory().collect { seen += it } }
            runCurrent()
            titles.sameThemes = others(20, 20)
            titles.watched.value = listOf(watched(1, "One Night", percent = 60))
            runCurrent()
            assertEquals(1, seen.size)
            titles.watched.value = listOf(watched(2, "Two Moons"), watched(1, "One Night", percent = 60))
            runCurrent()
            assertEquals(2, seen.size)
        }

    @Test
    fun aPlaceOnlyHasItsKindAndLanguage() =
        test {
            titles.sameThemes = others(0, 20)
            titles.watched.value = listOf(watched(1, "One Night"), watched(2, "Two Moons", kind = TitleKind.Show))
            assertEquals(listOf("One Night"), titles.suggest.fromHistory(TitleKind.Movie, "EN").because())
            assertEquals(listOf("Two Moons"), titles.suggest.fromHistory(TitleKind.Show, "EN").because())
            assertEquals(emptyList(), titles.suggest.fromHistory(TitleKind.Movie, "FR"))
        }

    @Test
    fun onceAMovieIsOverOthersLikeItAreOffered() =
        test {
            val seed = watched(1, "One Night")
            titles.watched.value = listOf(seed)

            fun next() =
                WatchNextViewModel(
                    seed.playable.title,
                    titles,
                    GetTitleDetails(titles, world.vault, titles, titles, world.clock),
                    titles.suggest,
                )
            val none = next()
            runCurrent()
            assertEquals(emptyList(), none.titles.value)
            titles.sameThemes = others(0, 3)
            val some = next()
            assertEquals(null, some.titles.value)
            runCurrent()
            assertEquals(3, some.titles.value?.size)
        }
}
