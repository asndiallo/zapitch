@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package app.zapitch.core

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import platform.Foundation.NSFileManager
import platform.Foundation.NSFilePosixPermissions
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding

/**
 * Passes what's in [keychains] from one version of the Mac app to the next. Without an Apple team's signature, macOS
 * lets only the very build that saved an item read it, and asks for the Mac's password for any other. Any build may
 * replace one though, which makes it its own. So the version being replaced leaves what it can read in [file], and the
 * next one saves it again.
 *
 * The file isn't encrypted, as whatever opened it would have to be beside it. Only this user can read it, backups leave
 * it out, and it's gone once the next version opens.
 */
internal class KeychainHandover(
    private val keychains: List<KeychainText>,
    private val file: String,
) {
    private val files = NSFileManager.defaultManager

    /** For just before the app is replaced. */
    fun leave() {
        val items =
            keychains
                .associate { keychain ->
                    val texts = keychain.keys().mapNotNull { key -> keychain.read(key)?.let { key to it } }
                    keychain.service to texts.toMap()
                }.filterValues { it.isNotEmpty() }
        if (items.isEmpty()) return
        val data = NSString.create(string = Json.encodeToString(format, items)).dataUsingEncoding(NSUTF8StringEncoding)
        files.createFileAtPath(file, data, mapOf(NSFilePosixPermissions to OWNER_ONLY))
        NSURL.fileURLWithPath(file).setResourceValue(true, NSURLIsExcludedFromBackupKey, null)
    }

    /** For before anything is read, each time the app opens. The file goes even if it's damaged. */
    fun take() {
        val data = files.contentsAtPath(file) ?: return
        val text = NSString.create(data, NSUTF8StringEncoding)?.toString().orEmpty()
        val items =
            try {
                Json.decodeFromString(format, text)
            } catch (_: IllegalArgumentException) {
                emptyMap()
            }
        for (keychain in keychains) {
            items[keychain.service].orEmpty().forEach { (key, value) ->
                try {
                    keychain.write(key, value)
                } catch (_: IllegalStateException) {
                    // It stays as the last version saved it, and macOS asks for the password.
                }
            }
        }
        files.removeItemAtPath(file, null)
    }

    private companion object {
        val format = MapSerializer(String.serializer(), MapSerializer(String.serializer(), String.serializer()))

        /** 0600 */
        const val OWNER_ONLY = 384
    }
}
