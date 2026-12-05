package app.zapitch.domain

import app.zapitch.domain.model.Genres
import kotlin.test.Test
import kotlin.test.assertEquals

/** Shapes measured on a real provider: shows' lists use "/" and "&", movies' details use ",", in several languages. */
class GenresTest {
    @Test
    fun splitsShowGenresAtSlashesAndAmpersands() =
        assertEquals(
            listOf("action", "adventure", "sci-fi", "fantasy"),
            Genres.of("Action & Adventure / Sci-Fi & Fantasy"),
        )

    @Test
    fun splitsMovieGenresAtCommas() = assertEquals(listOf("drama", "thriller"), Genres.of("Drama, Thriller"))

    @Test
    fun keepsOneGenreAndOtherLanguages() {
        assertEquals(listOf("drama"), Genres.of(" Drama "))
        assertEquals(listOf("comédie", "drame"), Genres.of("Comédie / Drame"))
        assertEquals(listOf("دراما"), Genres.of("دراما"))
    }

    @Test
    fun dropsEmptyPartsAndRepeats() {
        assertEquals(emptyList(), Genres.of(""))
        assertEquals(emptyList(), Genres.of(" / , "))
        assertEquals(listOf("drama"), Genres.of("Drama / drama"))
    }

    @Test
    fun keepsHyphenatedGenresWhole() = assertEquals(listOf("sci-fi", "war"), Genres.of("Sci-Fi - War"))
}
