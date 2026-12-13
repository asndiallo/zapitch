package app.zapitch.pairing

import app.zapitch.presentation.pairing.SignInSubmission
import app.zapitch.presentation.signin.SignInField
import app.zapitch.presentation.signin.SignInMethod
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** What the sign-in form sends, once opened. */
internal object SealedSubmission {
    /** Must match the page's script. */
    const val CONTEXT = "zapitch-pairing-1"
    private const val MAX_FIELD_LENGTH = 2_048

    fun open(
        key: ByteArray,
        sealed: ByteArray,
    ): SignInSubmission? = SealedMessage.open(key, CONTEXT, sealed)?.let(::read)

    fun read(message: ByteArray): SignInSubmission? =
        try {
            Json.decodeFromString<SubmissionDto>(message.decodeToString()).toSubmission()
        } catch (_: SerializationException) {
            null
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
