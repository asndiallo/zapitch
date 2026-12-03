package app.zapitch.tv.platform

import android.content.Context
import androidx.core.content.edit
import app.zapitch.domain.model.ProviderAccount
import app.zapitch.domain.model.SourceId
import app.zapitch.domain.port.AccountVault
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONException

/** Keeps logins encrypted on this device only. */
class KeystoreAccountVault(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
    preferencesName: String = "account",
    cipher: KeystoreCipher = KeystoreCipher("zapitch-account"),
) : AccountVault {
    private val sealed = SealedText(cipher)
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
            val encrypted = sealed.seal(AccountCodec.encode(account))
            preferences.edit(commit = true) {
                putString(key(source), encrypted)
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
            sealed.open(stored)?.let(AccountCodec::decode)
        } catch (_: JSONException) {
            null
        }

    private fun key(source: SourceId) = "source-${source.value}"

    private companion object {
        const val LEGACY_LOGIN = "login"
        val LEGACY_SOURCE = SourceId(1)
    }
}
