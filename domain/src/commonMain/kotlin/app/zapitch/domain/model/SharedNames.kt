package app.zapitch.domain.model

/**
 * What a profile or a source is called on all of a person's devices, and was [former]ly. Two devices that were each set
 * up on their own have two names for the same one, and settle on one of them once they meet. A third that hasn't heard
 * of it still uses the other.
 */
public data class SharedNames(
    val id: SharedId,
    val former: Set<SharedId> = emptySet(),
) {
    public val all: Set<SharedId> get() = former + id

    public fun isSameAs(other: SharedNames): Boolean = all.any { it in other.all }

    /** The same whichever device asks, so both settle on it without a word. */
    public fun mergedWith(other: SharedNames): SharedNames {
        val either = all + other.all
        val settled = if (id.value <= other.id.value) id else other.id
        return SharedNames(settled, either - settled)
    }
}
