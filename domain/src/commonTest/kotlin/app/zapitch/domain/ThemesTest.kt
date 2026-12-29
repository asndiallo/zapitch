package app.zapitch.domain

import app.zapitch.domain.catalog.Likeness
import app.zapitch.domain.catalog.Themes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThemesTest {
    private fun overlap(
        one: String,
        other: String,
    ) = Themes.of(one).overlap(Themes.of(other))

    @Test
    fun theSameThingsAreRecognizedAcrossLanguages() {
        listOf(
            "ACTION/AVENTURE" to "action, adventure",
            "|FR| HORREUR/EPOUVANTE" to "Horror",
            "COMÉDIE/DRAME" to "Comedy & Drama",
            "SCIENCE/FICTION/FANTASTIQUE" to "Sci-Fi & Fantasy",
            "CIENCIA FICCION" to "Science Fiction",
            "WEIHNACHTS FILME" to "CHRISTMAS MOVIES",
            "دراما" to "Drama",
        ).forEach { (one, other) -> assertEquals(1f, overlap(one, other), "$one, $other") }
    }

    @Test
    fun namesThatSayNothingHaveNoThemes() {
        listOf("4K MOVIES", "TOP SERIES", "NETFLIX", "Warner", "").forEach { assertTrue(Themes.of(it).isEmpty, it) }
        assertEquals(0f, Themes.None.overlap(Themes.None))
    }

    @Test
    fun sharingDramaSaysLessThanSharingAnythingElse() {
        assertTrue(overlap("drama, crime", "crime") > Likeness.MIN_GENRE_OVERLAP)
        assertTrue(overlap("drama, crime", "drama") < Likeness.MIN_GENRE_OVERLAP)
        assertTrue(overlap("drama, crime", "drama, crime") > overlap("drama, crime", "crime"))
        assertEquals(0f, overlap("comedy", "horror"))
    }

    @Test
    fun wellKnownTitlesFromTheSameTimeComeFirst() {
        assertTrue(Likeness.of(1f, 2010, 2012) > Likeness.of(1f, 2010, 1980))
        assertTrue(Likeness.of(1f, 2010, 2010) > Likeness.of(1f, 2010, null))
        assertTrue(Likeness.copies(8) > Likeness.copies(1))
        assertEquals(Likeness.copies(12), Likeness.copies(40))
    }
}
