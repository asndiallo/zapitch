package app.zapitch.tv.platform

import android.content.Context
import androidx.core.content.edit
import app.zapitch.core.SecretText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Encrypted like logins, in preferences of its own. */
class KeystoreSecret(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
    preferencesName: String,
    cipher: KeystoreCipher = KeystoreCipher("zapitch-account"),
) : SecretText {
    private val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    private val sealed = SealedText(cipher)

    override suspend fun read(): String? =
        withContext(ioDispatcher) { preferences.getString(KEY, null)?.let(sealed::open) }

    override suspend fun write(text: String) {
        withContext(ioDispatcher) {
            val encrypted = sealed.seal(text)
            preferences.edit(commit = true) { putString(KEY, encrypted) }
        }
    }

    private companion object {
        const val KEY = "secret"
    }
}
