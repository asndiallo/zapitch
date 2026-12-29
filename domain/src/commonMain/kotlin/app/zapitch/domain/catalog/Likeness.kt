package app.zapitch.domain.catalog

import kotlin.math.abs
import kotlin.math.ln

/**
 * How good a suggestion one title is for another. Ratings have no say: providers give unknown titles tens. How many
 * lists of a provider carry a title does, as the well-known ones are in many.
 */
public object Likeness {
    /** Less in common than this says too little, when a title's own genres are known. */
    public const val MIN_GENRE_OVERLAP: Float = 0.5f

    /** Before [copies] are counted. A title from about the same time is likelier to please. */
    public fun of(
        overlap: Float,
        year: Int?,
        other: Int?,
    ): Float {
        val closeness =
            if (year == null || other == null || other == 0) UNKNOWN_YEAR else 1 / (1 + abs(year - other) / HALF_YEARS)
        return overlap * closeness
    }

    /** Up to a point: a short name in dozens of lists is several different titles. */
    public fun copies(count: Long): Float = ln(1f + minOf(count, MAX_COPIES))

    private const val UNKNOWN_YEAR = 0.5f
    private const val HALF_YEARS = 15f
    private const val MAX_COPIES = 12L
}
