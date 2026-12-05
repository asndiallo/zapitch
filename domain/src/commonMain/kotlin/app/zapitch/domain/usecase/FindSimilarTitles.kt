package app.zapitch.domain.usecase

import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.port.TitleReader

/**
 * Titles like one: those sharing its genre, or else those in its category. Lists of movies carry no genre, so a
 * movie's comes from its details once opened, and most movies fall back to their category.
 */
public class FindSimilarTitles(
    private val reader: TitleReader,
) {
    public suspend operator fun invoke(key: TitleKey): List<Title> =
        reader.sameGenre(key, MAX).ifEmpty { reader.sameCategory(key, MAX) }

    private companion object {
        const val MAX = 20
    }
}
