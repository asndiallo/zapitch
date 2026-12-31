package app.zapitch.domain

import app.zapitch.domain.catalog.SearchText
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchTextTest {
    @Test
    fun ignoresCaseAccentsAndMarks() {
        assertEquals("amelie", SearchText.of("Amélie"))
        assertEquals("spiderman 2", SearchText.of("Spider-Man: 2"))
        assertEquals("oceans eleven", SearchText.of("Ocean’s Eleven"))
        assertEquals("walle", SearchText.of("WALL·E"))
        assertEquals("100 pure", SearchText.of("100% Pure"))
    }

    @Test
    fun leavesOneSpaceBetweenWords() {
        assertEquals("pl interstellar", SearchText.of(" PL -  Interstellar "))
        assertEquals("tom jerry", SearchText.of("Tom & Jerry"))
    }

    @Test
    fun keepsOtherScripts() {
        assertEquals("новости 24", SearchText.of("Новости 24"))
        // Vowel signs are part of the word.
        assertEquals("हिन्दी", SearchText.of("हिन्दी"))
    }

    @Test
    fun aNameOfMarksAloneKeepsThem() {
        assertEquals("???", SearchText.of("???"))
        assertEquals("", SearchText.of("  "))
    }
}
