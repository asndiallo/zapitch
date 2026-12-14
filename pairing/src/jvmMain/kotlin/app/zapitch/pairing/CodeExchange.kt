package app.zapitch.pairing

import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Agrees on keys with one other device, and on six digits both show. Must match `TvLink.swift`.
 *
 * Each side makes a P-256 key and a nonce. The other device first commits to its own with their SHA-256, then gets
 * this one's, then shows what it committed to. The digits come from all four, so someone in between, who needs the two
 * screens to agree, can't try keys until they do: one blind guess in a million is all there is, and the person sees it
 * fail. The keys come from the P-256 agreement through HKDF-SHA256, one for each thing they're used for. The one called
 * "proof" is what the other device shows when it asks for the content.
 *
 * [context] ties keys and digits to one use and format.
 */
internal class CodeExchange(
    private val context: String,
    private val random: SecureRandom = SecureRandom(),
) {
    class Hello(
        val key: ByteArray,
        val nonce: ByteArray,
    )

    private class Pending(
        val commitment: ByteArray,
        val mine: P256,
        val hello: Hello,
    )

    private class Agreed(
        val secret: ByteArray,
        val transcript: ByteArray,
    )

    private var pending: Pending? = null
    private var agreed: Agreed? = null

    /** Null once a device has been found: there's only one. */
    @Synchronized
    fun hello(commitment: ByteArray): Hello? {
        if (agreed != null || commitment.size != HASH_BYTES) return null
        val mine = P256(random)
        val hello = Hello(mine.publicKey, ByteArray(NONCE_BYTES).also(random::nextBytes))
        pending = Pending(commitment, mine, hello)
        return hello
    }

    /** The digits to show, or null when [theirs] isn't what was committed to. */
    @Synchronized
    fun reveal(theirs: Hello): String? {
        val found = pending ?: return null
        // Each commitment is good for one answer.
        pending = null
        val committed = MessageDigest.isEqual(sha256(theirs.key, theirs.nonce), found.commitment)
        if (theirs.nonce.size != NONCE_BYTES || !committed) return null
        val secret = found.mine.agree(theirs.key) ?: return null
        val transcript = sha256(theirs.key, found.hello.key, theirs.nonce, found.hello.nonce)
        agreed = Agreed(secret, transcript)
        val number = BigInteger(1, sha256("$context code".encodeToByteArray(), transcript).copyOf(Int.SIZE_BYTES))
        return number.mod(BigInteger.valueOf(CODES)).toString().padStart(CODE_LENGTH, '0')
    }

    /** Whether [given] shows that it comes from the device found: only the two can work it out. */
    @Synchronized
    fun isFrom(given: ByteArray): Boolean = agreed != null && MessageDigest.isEqual(key("proof"), given)

    /** For the device found, and one [use]. */
    @Synchronized
    fun key(use: String): ByteArray =
        checkNotNull(agreed) { "No device" }.let { hkdf(it.secret, it.transcript, "$context $use") }

    private companion object {
        const val HASH_BYTES = 32
        const val NONCE_BYTES = 32
        const val CODES = 1_000_000L
        const val CODE_LENGTH = 6
    }
}
