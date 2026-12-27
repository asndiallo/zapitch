@file:OptIn(ExperimentalForeignApi::class)

package app.zapitch.core.player

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDomainMask

/** Makes a place for each channel kept, in [caches], and deletes what an earlier run left if it ended without. */
internal class KeptStreams(
    private val caches: String,
) {
    /** This run's own, so what's left of others can be deleted while it's used. */
    private val ours = PREFIX + NSUUID().UUIDString
    private var count = 0

    fun next(): KeptStream = KeptStream("$caches/$ours/${++count}")

    fun clearLeftovers() {
        val files = NSFileManager.defaultManager
        files
            .contentsOfDirectoryAtPath(caches, error = null)
            .orEmpty()
            .filterIsInstance<String>()
            .filter { it.startsWith(PREFIX) && it != ours }
            .forEach { files.removeItemAtPath("$caches/$it", error = null) }
    }

    companion object {
        private const val PREFIX = "timeshift-"

        /** The app's own caches, which macOS leaves out of its backups. */
        fun ofThisApp(): KeptStreams {
            val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first()
            return KeptStreams("$caches/${NSBundle.mainBundle.bundleIdentifier ?: "app.zapitch"}")
        }
    }
}
