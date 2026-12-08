@file:OptIn(ExperimentalForeignApi::class)

package app.zapitch.core

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import app.zapitch.data.db.ZapitchDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

/**
 * Opens the app's database in its own folder of Application Support. Write-ahead logging, the native driver's default,
 * gives reads their own connections, so a refresh writing a guide doesn't hold up a list.
 */
internal fun appleDatabase(folder: String): SqlDriver {
    val base =
        requireNotNull(
            NSFileManager.defaultManager.URLForDirectory(
                NSApplicationSupportDirectory,
                NSUserDomainMask,
                null,
                true,
                null,
            ),
        ) { "No Application Support folder" }
    val path = requireNotNull(base.URLByAppendingPathComponent(folder)?.path) { "No folder for the database" }
    NSFileManager.defaultManager.createDirectoryAtPath(
        path,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )
    return NativeSqliteDriver(
        ZapitchDatabase.Schema,
        DATABASE,
        maxReaderConnections = READERS,
        onConfiguration = { it.copy(extendedConfig = it.extendedConfig.copy(basePath = path)) },
    )
}

private const val DATABASE = "zapitch.db"

/** As many as Search reads at once. */
private const val READERS = 3
