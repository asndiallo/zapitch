package app.zapitch.core

import app.zapitch.core.SecretText
import app.zapitch.domain.usecase.BackupShelf
import app.zapitch.presentation.backup.BackupContent

/**
 * What `AutomaticBackups.swift` writes, and when. What can fail says so, as an exception Swift isn't told of closes the
 * app.
 */
public class AppleBackups internal constructor(
    private val codes: SecretText,
    private val gather: suspend () -> BackupContent,
) {
    /** The one recovery code of every automatic backup of this device. Null when there's none, or it can't be read. */
    @Throws(Exception::class)
    public suspend fun code(): String? = codes.read()

    @Throws(Exception::class)
    public suspend fun keep(code: String): Unit = codes.write(code)

    @Throws(Exception::class)
    public suspend fun content(): BackupContent = gather()

    public fun isDue(
        last: Long?,
        every: Long,
        now: Long,
    ): Boolean = BackupShelf.isDue(last, every, now)

    /** The names and the choice of old files, for the backups of [device]. */
    public fun shelf(device: String): BackupShelf = BackupShelf(device)
}
