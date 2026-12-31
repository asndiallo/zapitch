package app.zapitch.domain.catalog

import kotlin.math.abs

/**
 * Finds names in which each word typed is there, give or take a mistake: a letter missing, added, changed or swapped
 * with the next. Both sides are as [SearchText] writes them. For one search at a time, as it reuses its memory.
 */
public class NearName private constructor(
    /** Longest first: the least common, so they rule out the most names. */
    private val words: List<String>,
) {
    /**
     * For each word, longest first, parts of it of which one at least is in any name [mistakesIn] accepts for a single
     * mistake, and nearly any for two. A database looks for them quickly, and leaves few names to compare.
     */
    public val pieces: List<List<String>> = words.map(::piecesOf)

    private val longest = words.first().length
    private var row = IntArray(longest + 1)
    private var previous = IntArray(longest + 1)
    private var beforeThat = IntArray(longest + 1)

    /** How many mistakes [name] takes in all, or null when a word isn't in it. */
    public fun mistakesIn(name: String): Int? {
        var all = 0
        for (word in words) all += mistakesIn(name, word) ?: return null
        return all
    }

    private fun mistakesIn(
        name: String,
        word: String,
    ): Int? {
        if (word in name) return 0
        val allowed = allowedIn(word)
        if (allowed == 0) return null
        var fewest = allowed + 1
        var start = 0
        while (start < name.length) {
            val space = name.indexOf(' ', start)
            val end = if (space < 0) name.length else space
            if (abs(end - start - word.length) <= allowed) {
                fewest = minOf(fewest, distance(name, start, end, word, allowed))
            }
            start = end + 1
        }
        return fewest.takeIf { it <= allowed }
    }

    /** Between [word] and a part of [name], or more than [allowed] as soon as that's certain. */
    private fun distance(
        name: String,
        start: Int,
        end: Int,
        word: String,
        allowed: Int,
    ): Int {
        for (column in 0..word.length) previous[column] = column
        for (at in start until end) {
            row[0] = at - start + 1
            var least = row[0]
            for (column in 1..word.length) {
                val changed = if (name[at] == word[column - 1]) 0 else 1
                var cost = minOf(previous[column] + 1, row[column - 1] + 1, previous[column - 1] + changed)
                val swapped =
                    at > start && column > 1 && name[at] == word[column - 2] && name[at - 1] == word[column - 1]
                if (swapped) cost = minOf(cost, beforeThat[column - 2] + 1)
                row[column] = cost
                least = minOf(least, cost)
            }
            if (least > allowed) return least
            val oldest = beforeThat
            beforeThat = previous
            previous = row
            row = oldest
        }
        return previous[word.length]
    }

    public companion object {
        /** The most [pieces] a word has. */
        public const val MAX_PIECES: Int = 5

        /** Null when every word is too short to tell a mistake from another word. */
        public fun of(searched: String): NearName? =
            searched
                .split(' ')
                .filter { it.isNotEmpty() }
                .sortedByDescending { it.length }
                .takeIf { words -> words.isNotEmpty() && allowedIn(words.first()) > 0 }
                ?.let(::NearName)

        private fun allowedIn(word: String) =
            when {
                word.length < MIN_FOR_ONE -> 0
                word.length < MIN_FOR_TWO -> 1
                else -> 2
            }

        /** One part more than the mistakes allowed, so one stays whole, unless letters are swapped across a cut. */
        private fun piecesOf(word: String): List<String> {
            val parts = allowedIn(word) + 1
            if (parts == 1) return listOf(word)
            val cuts = (0..parts).map { it * word.length / parts }
            return cuts.zipWithNext { from, to -> word.substring(from, to) } +
                cuts.subList(1, parts).map { acrossCut(word, it) }
        }

        /** The letters around [cut] as they are when the two beside it were swapped. */
        private fun acrossCut(
            word: String,
            cut: Int,
        ): String =
            word.substring(maxOf(0, cut - 2), cut - 1) + word[cut] + word[cut - 1] +
                word.substring(cut + 1, minOf(word.length, cut + 2))

        private const val MIN_FOR_ONE = 4
        private const val MIN_FOR_TWO = 8
    }
}
