package app.zapitch.tv.platform

import app.zapitch.domain.port.PinHasher
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PBKDF2 with SHA-256. Changing [ITERATIONS] makes every stored PIN wrong, so it needs a migration that clears them.
 *
 * Kept quick enough for a cheap TV, since four digits fall to any count of rounds; the wait after wrong tries is what
 * protects them.
 */
class Pbkdf2PinHasher : PinHasher {
    private val random = SecureRandom()

    override fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also(random::nextBytes)

    override fun hash(
        pin: String,
        salt: ByteArray,
    ): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, HASH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private companion object {
        const val ALGORITHM = "PBKDF2WithHmacSHA256"
        const val ITERATIONS = 20_000
        const val HASH_BITS = 256
        const val SALT_BYTES = 16
    }
}
