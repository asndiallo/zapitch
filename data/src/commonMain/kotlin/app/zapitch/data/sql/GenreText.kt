package app.zapitch.data.sql

import app.zapitch.domain.model.Genres

/** Genres as the database keeps them, "|drama|romance|", so that one genre is found whole. */
internal object GenreText {
    const val SEPARATOR = "|"

    /** Null when there's no genre in [text]. */
    fun of(text: String?): String? =
        text
            ?.let(Genres::of)
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString(SEPARATOR, prefix = SEPARATOR, postfix = SEPARATOR) { it.replace(SEPARATOR, " ") }

    fun genres(stored: String): List<String> = stored.split(SEPARATOR).filter { it.isNotEmpty() }

    /**
     * The id of a genre set: its text's 64-bit FNV-1a hash, so a title gets it without asking the database. A few hundred
     * sets make two sharing one about as likely as one in 10^14.
     */
    fun idOf(genres: String): Long {
        var hash = FNV_OFFSET
        for (char in genres) {
            hash = (hash xor char.code.toLong()) * FNV_PRIME
        }
        return hash
    }

    private const val FNV_OFFSET = -3750763034362895579L
    private const val FNV_PRIME = 1099511628211L
}
