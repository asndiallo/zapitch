package app.zapitch.core

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** One item of the Keychain. */
internal class KeychainSecret(
    private val keychain: KeychainText,
    private val key: String,
    private val io: CoroutineDispatcher,
) : SecretText {
    override suspend fun read(): String? = withContext(io) { keychain.read(key) }

    override suspend fun write(text: String): Unit = withContext(io) { keychain.write(key, text) }

    companion object {
        const val DEVICES_SERVICE = "app.zapitch.devices"
        const val DEVICES = "devices"
        const val BACKUPS_SERVICE = "app.zapitch.backups"
        const val BACKUP_CODE = "code"
    }
}
