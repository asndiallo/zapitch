package app.zapitch.domain.catalog

/**
 * What a search asks for when it's a genre or a kind of list rather than a name, such as "turkish drama" or "netflix
 * comedy movies". Everything in it has to fit a title: each genre by the title's own or by a category it's in, and each
 * other word by a category's name.
 */
public class Topic private constructor(
    /** One genre in each, in any language [Themes] knows. */
    public val genres: List<Themes>,
    /** The others, as [SearchText] writes them. */
    public val words: List<String>,
) {
    /** A category's name, taken apart once for all of a topic. */
    public class CategoryName(
        name: String,
    ) {
        private val themes = Themes.of(name)

        // "STAND-UP" is searched as "standup", while "DOCUMENTARY/MUSIC" is two words.
        private val words = (SearchText.of(name).split(' ') + partsOf(name)).toSet()

        public fun isAbout(genre: Themes): Boolean = genre in themes

        /** By the whole word, or by the start of a longer one: "korea" is in "KOREAN SERIES". */
        public fun has(word: String): Boolean =
            word in words || (word.length >= MIN_START && words.any { it.startsWith(word) })
    }

    public companion object {
        /** Null when nothing in [text] can be a genre or a category. */
        public fun of(text: String): Topic? {
            // Genres are read with the marks, as "science-fiction" is two words, and other words without.
            val byGenre =
                text
                    .split(' ')
                    .map { SearchText.of(it) to Themes.of(it) }
                    .filter { (word, _) -> word.isNotEmpty() && word !in SAY_NOTHING }
            val hasFiction = byGenre.any { (_, themes) -> Themes.of("fiction") in themes }
            val genres = byGenre.map { it.second }.filter { !it.isEmpty }
            val words =
                byGenre
                    .filter { (word, themes) -> themes.isEmpty && !(hasFiction && word in OF_SCIENCE_FICTION) }
                    .map { it.first }
            val fits = words.all { it.length >= MIN_WORD } && genres.size + words.size in 1..MAX_PARTS
            return if (fits) Topic(genres.distinct(), words.distinct()) else null
        }

        private fun partsOf(name: String): List<String> {
            val spaced = FoldedText.of(name).map { if (it.isLetterOrDigit()) it else ' ' }
            return spaced.joinToString("").split(' ').filter { it.isNotEmpty() }
        }

        /** Every list is of these. */
        private val SAY_NOTHING =
            setOf("movie", "movies", "film", "films", "show", "shows", "series", "serie", "tv", "and", "et", "y", "und")

        /** The rest of "science fiction" and "sci fi", which says no more than its other half. */
        private val OF_SCIENCE_FICTION = setOf("science", "fi")

        /** Shorter ones are countries, which start every category's name. */
        private const val MIN_WORD = 3
        private const val MIN_START = 5

        /** More words than this are a name. */
        private const val MAX_PARTS = 4
    }
}
