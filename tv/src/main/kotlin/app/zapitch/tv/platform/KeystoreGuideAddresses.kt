package app.zapitch.tv.platform

import android.content.Context
import androidx.core.content.edit
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.GuideAddresses
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException

/** Encrypted like logins, since a guide's address can carry a personal key. */
class KeystoreGuideAddresses(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
    preferencesName: String = "guides",
    cipher: KeystoreCipher = KeystoreCipher("zapitch-account"),
) : GuideAddresses {
    private val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    private val sealed = SealedText(cipher)

    override suspend fun of(source: SourceId): List<String> =
        withContext(ioDispatcher) {
            val text = preferences.getString(key(source), null)?.let(sealed::open) ?: return@withContext emptyList()
            try {
                JSONArray(text).let { array -> List(array.length(), array::getString) }
            } catch (_: JSONException) {
                emptyList()
            }
        }

    override suspend fun save(
        source: SourceId,
        addresses: List<String>,
    ) {
        withContext(ioDispatcher) {
            preferences.edit(commit = true) {
                if (addresses.isEmpty()) {
                    remove(key(source))
                } else {
                    putString(key(source), sealed.seal(JSONArray(addresses).toString()))
                }
            }
        }
    }

    override suspend fun remove(source: SourceId) {
        withContext(ioDispatcher) { preferences.edit(commit = true) { remove(key(source)) } }
    }

    private fun key(source: SourceId) = "source-${source.value}"
}
