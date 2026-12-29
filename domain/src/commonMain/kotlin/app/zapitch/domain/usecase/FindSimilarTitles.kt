package app.zapitch.domain.usecase

import app.zapitch.domain.catalog.TitleName
import app.zapitch.domain.model.Title
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.port.SimilarTitles
import app.zapitch.domain.port.TitleReader

/** Titles like one: its series first, then those about the same things. */
public class FindSimilarTitles(
    private val reader: TitleReader,
    private val similar: SimilarTitles,
) {
    /** With others of its category when few are like it, as a list of movies says little about each. */
    public suspend operator fun invoke(key: TitleKey): List<Title> {
        val alike = alike(key)
        if (alike.size >= FEW) return alike
        val own = reader.find(key)?.let { setOf(TitleName.key(it.name)) }.orEmpty()
        return distinct(alike + similar.sameCategory(key, MAX), own)
    }

    /** Only those with a reason to be suggested, without any whose [TitleName.key] is in [without]. */
    public suspend fun alike(
        key: TitleKey,
        without: Set<String> = emptySet(),
    ): List<Title> {
        val title = reader.find(key) ?: return emptyList()
        val left = without + TitleName.key(title.name)
        val series = distinct(similar.sameSeries(title), left).take(MAX_OF_SERIES)
        // More than are shown, as copies and those left out go.
        return distinct(series + similar.sameThemes(key, MAX * 3), left)
    }

    private fun distinct(
        titles: List<Title>,
        without: Set<String>,
    ): List<Title> {
        val seen = without.toMutableSet()
        return titles
            .asSequence()
            .filter { seen.add(TitleName.key(it.name)) }
            .take(MAX)
            .toList()
    }

    public companion object {
        private const val MAX = 20

        /** A long series leaves room for something else. */
        private const val MAX_OF_SERIES = 8

        /** Fewer than this don't make a row. */
        internal const val FEW = 6
    }
}
