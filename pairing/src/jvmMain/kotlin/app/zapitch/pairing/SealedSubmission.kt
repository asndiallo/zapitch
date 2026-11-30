package app.zapitch.pairing

import app.zapitch.presentation.pairing.SignInSubmission
import app.zapitch.presentation.signin.SignInField
import app.zapitch.presentation.signin.SignInMethod
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM, laid out as nonce, then ciphertext with tag. Only someone who read the QR code has the key, so a
 * message that opens also proves where it came from.
 */
internal object SealedSubmission {
    const val KEY_BYTES = 32
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private const val MAX_FIELD_LENGTH = 2_048

    /** Ties a message to this use and format. Must match the page's script. */
    private val context = "zapitch-pairing-1".encodeToByteArray()

    fun open(
        key: ByteArray,
        sealed: ByteArray,
    ): SignInSubmission? {
        if (sealed.size <= NONCE_BYTES) return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(TAG_BITS, sealed, 0, NONCE_BYTES),
            )
            cipher.updateAAD(context)
            val text = cipher.doFinal(sealed, NONCE_BYTES, sealed.size - NONCE_BYTES).decodeToString()
            Json.decodeFromString<SubmissionDto>(text).toSubmission()
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: SerializationException) {
            null
        }
    }

    private fun SubmissionDto.toSubmission(): SignInSubmission? {
        val chosen = SignInMethod.entries.firstOrNull { it.name == method } ?: return null
        val entered: Map<SignInField, String> = chosen.fields.associateWith { values[it.name].orEmpty().trim() }
        val valid = entered.values.all { it.isNotEmpty() && it.length <= MAX_FIELD_LENGTH }
        return if (valid) SignInSubmission(chosen, entered) else null
    }

    @Serializable
    private data class SubmissionDto(
        val method: String,
        val values: Map<String, String>,
    )
}
