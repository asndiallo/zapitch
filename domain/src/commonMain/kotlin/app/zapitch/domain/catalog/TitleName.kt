package app.zapitch.domain.catalog

/** What a provider's name for a movie or a show says about which one it is. */
public object TitleName {
    /** The start of a name that others of its series share. */
    public class Series internal constructor(
        /** As written, "Night-Train" for "Night-Train: Far From Home". */
        public val start: String,
        private val key: String,
    ) {
        public operator fun contains(name: String): Boolean = series(name)?.key == key
    }

    /**
     * The same for copies of one title: "Night Train 2: Lost In The Snow" and "Night Train 2 Lost in the Snow (1992) JANE
     * DOE". Providers write actors' names in capitals after some.
     */
    public fun key(name: String): String {
        val words = words(name)
        val actors = words.takeLastWhile(::isShouted).size
        val hasActors = actors >= MIN_ACTOR_WORDS && actors < words.size
        val own = if (hasActors) words.dropLast(actors) else words
        // Some lists number the first of a series, and others don't.
        return compact((if (own.size > 1 && own.last() == "1") own.dropLast(1) else own).joinToString(""))
    }

    /** Null when what's left of the name is too short to tell a series by. */
    public fun series(name: String): Series? {
        val words = words(name)
        val start = ArrayList<String>()
        for ((index, word) in words.withIndex()) {
            if (index > 0 && (word == "-" || isNumber(word) || isPart(word, words.getOrNull(index + 1)))) break
            start += word.trimEnd(':', ',')
            if (word.endsWith(':')) break
        }
        val key = compact(start.joinToString(""))
        return Series(start.joinToString(" "), key).takeIf { key.count(Char::isLetter) >= MIN_SERIES_LETTERS }
    }

    /** Without what's in brackets: years, countries and languages. */
    private fun words(name: String): List<String> {
        val bare = StringBuilder(name.length)
        var depth = 0
        for (char in name) {
            when (char) {
                '(', '[' -> depth++
                ')', ']' -> if (depth > 0) depth--
                else -> if (depth == 0) bare.append(if (char.isWhitespace()) ' ' else char)
            }
        }
        return bare.split(' ').filter { it.isNotEmpty() }
    }

    private fun compact(text: String) = FoldedText.of(text).filter { it.isLetterOrDigit() }

    private fun isShouted(word: String) = word.any(Char::isUpperCase) && word.none(Char::isLowerCase)

    private fun isNumber(word: String): Boolean {
        val bare = word.trimEnd(':', ',')
        return bare in romanNumbers || (bare.isNotEmpty() && bare.all(Char::isDigit))
    }

    private fun isPart(
        word: String,
        next: String?,
    ) = next != null && word.lowercase() in partWords && (isNumber(next) || next.lowercase().trimEnd(':') in countWords)

    private val romanNumbers = setOf("II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X")
    private val partWords = setOf("part", "chapter", "vol", "vol.", "volume", "episode", "partie", "chapitre", "teil")
    private val countWords = setOf("i", "one", "two", "three", "four", "five")
    private const val MIN_ACTOR_WORDS = 2
    private const val MIN_SERIES_LETTERS = 3
}
