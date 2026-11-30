package app.zapitch.tv.platform

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.security.GeneralSecurityException

/** Keeps logins encrypted on this device only. */
class KeystoreAccountVault(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
    preferencesName: String = "account",
    private val cipher: KeystoreCipher = KeystoreCipher("zapitch-account"),
) : AccountVault {
    private val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)

    override suspend fun load(source: SourceId): ProviderAccount? =
        withContext(ioDispatcher) {
            val stored = preferences.getString(key(source), null) ?: legacyLogin(source)
            stored?.let(::decrypt)
        }

    override suspend fun save(
        source: SourceId,
        account: ProviderAccount,
    ) {
        withContext(ioDispatcher) {
            val encrypted = cipher.encrypt(AccountCodec.encode(account).toByteArray())
            preferences.edit(commit = true) {
                putString(key(source), Base64.encodeToString(encrypted, Base64.NO_WRAP))
                if (source == LEGACY_SOURCE) remove(LEGACY_LOGIN)
            }
        }
    }

    override suspend fun remove(source: SourceId) {
        withContext(ioDispatcher) {
            preferences.edit(commit = true) {
                remove(key(source))
                if (source == LEGACY_SOURCE) remove(LEGACY_LOGIN)
            }
        }
    }

    /** Version 0.1 stored one login, which the database migration turned into source 1. */
    private fun legacyLogin(source: SourceId): String? =
        if (source == LEGACY_SOURCE) preferences.getString(LEGACY_LOGIN, null) else null

    /** An unreadable login, for example after the keystore was reset, means signing in again. */
    private fun decrypt(stored: String): ProviderAccount? =
        try {
            AccountCodec.decode(String(cipher.decrypt(Base64.decode(stored, Base64.NO_WRAP))))
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: JSONException) {
            null
        }

    private fun key(source: SourceId) = "source-${source.value}"

    private companion object {
        const val LEGACY_LOGIN = "login"
        val LEGACY_SOURCE = SourceId(1)
    }
}
