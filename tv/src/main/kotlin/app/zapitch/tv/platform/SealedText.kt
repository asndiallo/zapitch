package app.zapitch.tv.platform

import android.util.Base64
import java.security.GeneralSecurityException

/** Text encrypted with a keystore key, in a form preferences can hold. */
class SealedText(
    private val cipher: KeystoreCipher,
) {
    fun seal(text: String): String = Base64.encodeToString(cipher.encrypt(text.toByteArray()), Base64.NO_WRAP)

    /** Null when it can no longer be read, for example after the keystore was reset. */
    fun open(sealed: String): String? =
        try {
            String(cipher.decrypt(Base64.decode(sealed, Base64.NO_WRAP)))
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
}
