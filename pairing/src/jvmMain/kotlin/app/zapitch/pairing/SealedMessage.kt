package app.zapitch.pairing

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * What a phone sends: AES-256-GCM, laid out as nonce, then ciphertext with tag. Only someone who read the QR code has
 * the key, so a message that opens also proves where it came from. Must match `seal.js`.
 */
internal object SealedMessage {
    const val KEY_BYTES = 32
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128

    /** [context] ties a message to one use and format. Null for anything else. */
    fun open(
        key: ByteArray,
        context: String,
        sealed: ByteArray,
    ): ByteArray? {
        if (sealed.size <= NONCE_BYTES) return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val nonce = GCMParameterSpec(TAG_BITS, sealed, 0, NONCE_BYTES)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), nonce)
            cipher.updateAAD(context.encodeToByteArray())
            cipher.doFinal(sealed, NONCE_BYTES, sealed.size - NONCE_BYTES)
        } catch (_: GeneralSecurityException) {
            null
        }
    }
}
