package app.zapitch.domain.catalog

/**
 * What was typed to find a channel, compared with names more loosely than letter by letter: without accents and marks,
 * with a space forgotten, as in "skysports", with "plus" for "+", or with a word mistyped. For one search at a time, as
 * [NearName] is.
 */
public class ChannelWords private constructor(
    searched: String,
) {
    private val words = searched.split(' ')
    private val joined = searched.replace(" ", "")
    private val near = NearName.of(searched)
    private val writer = SearchText.Writer()
    private val saysPlus = PLUS in searched

    /** 0 when only accents, marks and spaces differ, more for each mistyped letter, or null when [name] isn't meant. */
    public fun mistakesIn(name: String): Int? {
        val spelled = if (saysPlus && '+' in name) name.replace("+", PLUS) else name
        val searched = writer.write(spelled)
        if (words.all { it in searched } || (joined.length >= MIN_JOINED && isIn(searched))) return 0
        return near?.mistakesIn(searched)
    }

    /** Whether [name] has [joined] once its spaces are left out. Without writing that down, as it's for every channel. */
    private fun isIn(name: String): Boolean = name.indices.any { name[it] == joined[0] && startsAt(name, it) }

    private fun startsAt(
        name: String,
        start: Int,
    ): Boolean {
        var matched = 0
        var at = start
        while (at < name.length && matched < joined.length) {
            if (name[at] == joined[matched]) {
                matched++
            } else if (name[at] != ' ') {
                return false
            }
            at++
        }
        return matched == joined.length
    }

    public companion object {
        /** Null when there's nothing to look for. */
        public fun of(text: String): ChannelWords? = SearchText.of(text).takeIf { it.isNotEmpty() }?.let(::ChannelWords)

        private const val PLUS = "plus"

        /** Shorter ones are found by chance, across the end of one word and the start of the next. */
        private const val MIN_JOINED = 5
    }
}
