package app.zapitch.domain

import app.zapitch.domain.catalog.NearName
import app.zapitch.domain.catalog.SearchText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NearNameTest {
    private fun mistakes(
        typed: String,
        name: String,
    ): Int? = NearName.of(SearchText.of(typed))?.mistakesIn(SearchText.of(name))

    @Test
    fun forgivesAMistakeInAWordAndTwoInALongOne() {
        assertEquals(2, mistakes("intersteler", "Interstellar"))
        assertEquals(1, mistakes("godfater", "The Godfather (1972)"))
        assertEquals(1, mistakes("ratatouile", "Ratatouille"))
        assertEquals(0, mistakes("matrix", "The Matrix"))
        assertNull(mistakes("intrstlr", "Interstellar"))
        assertNull(mistakes("heart", "Heist"))
    }

    @Test
    fun twoLettersSwappedAreOneMistake() {
        assertEquals(1, mistakes("dnue", "Dune"))
        assertEquals(1, mistakes("squid gmae", "Squid Game"))
        assertEquals(1, mistakes("oppenhiemer", "Oppenheimer"))
    }

    @Test
    fun everyWordHasToBeThere() {
        assertEquals(1, mistakes("lord of the rigns", "The Lord of the Rings"))
        assertNull(mistakes("lord of the rigns", "The Rings"))
    }

    @Test
    fun shortWordsAreTakenAsTyped() {
        assertNull(NearName.of("it"))
        assertNull(NearName.of("the xyz"))
        assertNull(NearName.of(""))
    }

    /** What the database looks for has to be in every name this accepts, or that name is never seen. */
    @Test
    fun aPieceIsLeftWhateverTheMistake() {
        for (word in listOf("dune", "narcos", "avengers", "inception", "interstellar")) {
            for (typed in oneMistake(word)) {
                val near = NearName.of(typed) ?: continue
                if (near.mistakesIn(word) == null) continue
                assertTrue(near.pieces.first().any { it in word }, "$typed for $word: ${near.pieces}")
            }
        }
    }

    private fun oneMistake(word: String): List<String> =
        word.indices.flatMap { at ->
            listOf(
                word.removeRange(at, at + 1),
                word.replaceRange(at, at + 1, "z"),
                word.substring(0, at) + "z" + word.substring(at),
            )
        } + (1 until word.length).map { word.substring(0, it - 1) + word[it] + word[it - 1] + word.substring(it + 1) }
}
