package app.zapitch.domain

import app.zapitch.domain.catalog.Themes
import app.zapitch.domain.catalog.Topic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TopicTest {
    private fun fits(
        typed: String,
        category: String,
    ): Boolean {
        val topic = assertNotNull(Topic.of(typed), typed)
        val name = Topic.CategoryName(category)
        return topic.genres.all(name::isAbout) && topic.words.all(name::has)
    }

    @Test
    fun aGenreIsFoundInAnyLanguage() {
        for (category in listOf("EN| COMEDY SERIES", "FR| COMÉDIE/DRAME", "AR| افلام اجنبي كوميدي")) {
            assertTrue(fits("comedy", category), category)
            assertTrue(fits("comédie", category), category)
            assertFalse(fits("horror", category), category)
        }
        for (typed in listOf("sci-fi", "sci fi", "science fiction", "Science-Fiction movies")) {
            assertTrue(fits(typed, "EN| SCIENCE FICTION/FANTASTY"), typed)
        }
    }

    @Test
    fun otherWordsAreLookedForInTheCategorysName() {
        assertTrue(fits("netflix", "FR| NETFLIX 2026"))
        assertTrue(fits("turkish series", "GR| TURKISH SERIES"))
        assertTrue(fits("korea", "IN| HINDI DUBBED / KOREAN WEBSERIES"))
        assertTrue(fits("stand-up comedy", "EN| STAND-UP COMEDY"))
        assertTrue(fits("music", "EN| 4K DOCUMENTARY/MUSIC/ STAND-UP"))
        assertFalse(fits("star", "EN| SHOWTIME/STARZ"), "short words are whole ones")
        assertFalse(fits("turkish drama", "EN| DRAMA"))
    }

    @Test
    fun whatSaysNothingIsNoTopic() {
        for (typed in listOf("", "movies", "tv series", "en", "fr comedy", "one two three four five")) {
            assertNull(Topic.of(typed), typed)
        }
    }

    @Test
    fun aGenreTypedTwiceIsOne() {
        assertEquals(listOf(Themes.of("comedy")), Topic.of("comedy comédie")?.genres)
    }
}
