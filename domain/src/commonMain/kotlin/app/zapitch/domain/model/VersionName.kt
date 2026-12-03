package app.zapitch.domain.model

/** A release's version, such as 0.3.0, compared number by number so that 0.10.0 comes after 0.9.0. */
public class VersionName private constructor(
    private val numbers: List<Int>,
) : Comparable<VersionName> {
    override fun compareTo(other: VersionName): Int {
        for (i in 0 until maxOf(numbers.size, other.numbers.size)) {
            val difference = numbers.getOrElse(i) { 0 }.compareTo(other.numbers.getOrElse(i) { 0 })
            if (difference != 0) return difference
        }
        return 0
    }

    override fun equals(other: Any?): Boolean = other is VersionName && compareTo(other) == 0

    override fun hashCode(): Int = numbers.dropLastWhile { it == 0 }.hashCode()

    override fun toString(): String = numbers.joinToString(".")

    public companion object {
        /** Reads "0.3.0" or a tag such as "v0.3.0". Anything else, a pre-release included, isn't a version. */
        public fun parse(text: String): VersionName? {
            val parts = text.removePrefix("v").split('.')
            if (parts.size !in 1..MAX_PARTS || parts.any { it.isEmpty() || it.length > MAX_DIGITS }) return null
            if (parts.any { part -> part.any { it !in '0'..'9' } }) return null
            return VersionName(parts.map(String::toInt))
        }

        private const val MAX_PARTS = 4
        private const val MAX_DIGITS = 6
    }
}
