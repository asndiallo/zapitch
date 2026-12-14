package app.zapitch.pairing

import app.zapitch.domain.model.DeviceKey
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.io.encoding.Base64

/**
 * One conversation with a paired device. Must match `SyncLink.swift`.
 *
 * Each side makes a P-256 key and a nonce for it. The other device shows with the paired key that it's the one, and
 * the session's two keys, one for each direction, come from the new agreement and the paired key together. So only the
 * two can talk, what was recorded from another session means nothing in this one, and a paired key that gets out later
 * doesn't open what was recorded before. Each message also carries its number, so none can be left out or repeated.
 */
internal class SyncSession private constructor(
    val key: ByteArray,
    val nonce: ByteArray,
    secret: ByteArray,
    transcript: ByteArray,
) {
    private val fromGuest = hkdf(secret, transcript, "$CONTEXT guest")
    private val fromHost = hkdf(secret, transcript, "$CONTEXT host")
    private var number = 0

    /** Null when it isn't the next message of the other device. */
    fun open(sealed: ByteArray): ByteArray? = SealedMessage.open(fromGuest, "$CONTEXT $number", sealed)

    /** The answer to what was just opened. */
    fun seal(answer: ByteArray): ByteArray = SealedMessage.seal(fromHost, "$CONTEXT ${number++}", answer)

    companion object {
        const val CONTEXT = "zapitch-sync-1"
        private const val NONCE_BYTES = 32

        /** Null unless [proof] shows that [key] and [nonce] come from the device that has [paired]. */
        fun start(
            paired: DeviceKey,
            key: ByteArray,
            nonce: ByteArray,
            proof: ByteArray,
            random: SecureRandom = SecureRandom(),
        ): SyncSession? {
            val shared = Base64.decode(paired.base64)
            val shown = hkdf(shared, sha256(key, nonce), "$CONTEXT proof")
            if (nonce.size != NONCE_BYTES || !MessageDigest.isEqual(shown, proof)) return null
            val mine = P256(random)
            val secret = mine.agree(key) ?: return null
            val myNonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
            val transcript = sha256(key, mine.publicKey, nonce, myNonce)
            return SyncSession(mine.publicKey, myNonce, secret + shared, transcript)
        }
    }
}
