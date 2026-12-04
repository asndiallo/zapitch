package app.zapitch.domain.model

/** What saving a profile does to its PIN. */
public sealed interface PinChange {
    public data object Keep : PinChange

    public data class Set(
        val digits: String,
    ) : PinChange {
        override fun toString(): String = "Set(redacted)"
    }

    public data object Remove : PinChange
}
