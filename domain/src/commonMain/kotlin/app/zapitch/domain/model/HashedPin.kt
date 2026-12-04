package app.zapitch.domain.model

/** A PIN as it's kept: salted and hashed, never the digits. */
public class HashedPin(
    public val hash: ByteArray,
    public val salt: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        other is HashedPin && hash.contentEquals(other.hash) && salt.contentEquals(other.salt)

    override fun hashCode(): Int = 31 * hash.contentHashCode() + salt.contentHashCode()

    override fun toString(): String = "HashedPin(redacted)"
}
