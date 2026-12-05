package app.zapitch.domain.model

/** How a profile's list of movies and shows is sorted. Each keeps the most recently added first among equals. */
public enum class MyListOrder {
    Added,

    /** A to Z. */
    Name,

    /** Newest first; those without a year last. */
    Year,

    /** Best first; those without a rating last. */
    Rating,
}
