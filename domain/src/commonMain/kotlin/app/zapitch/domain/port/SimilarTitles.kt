package app.zapitch.domain.port

import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey

/**
 * Titles like one, of its kind and its language, country or service, among those one profile can see. Only what's been
 * loaded: the provider isn't asked.
 */
public interface SimilarTitles {
    /** The language, country or service of a title, or null when the profile can't see it. */
    public suspend fun groupOf(key: TitleKey): String?

    /** Others of its series, oldest first, copies of one title included. */
    public suspend fun sameSeries(title: Title): List<Title>

    /** Those about the same things, likeliest to please first. Empty when nothing says what it's about. */
    public suspend fun sameThemes(
        key: TitleKey,
        max: Int,
    ): List<Title>

    /** Others in its categories, in their order there. */
    public suspend fun sameCategory(
        key: TitleKey,
        max: Int,
    ): List<Title>
}
