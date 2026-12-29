package app.zapitch.presentation.backup

/** No device on the network can reach this one, for example because there is no network. */
public class BackupUnavailableException : Exception("backup unavailable")

/** What goes in a backup, as text, and the names of the sources it had to leave out. */
public class BackupContent(
    public val text: String,
    public val leftOut: List<String>,
    /** Whether there's no profile in it, so nothing to keep. */
    public val isEmpty: Boolean = false,
) {
    override fun toString(): String = "BackupContent(redacted)"
}

/** An encrypted [file], which only [code] opens. */
public class SealedBackup(
    public val file: ByteArray,
    public val code: String,
) {
    override fun toString(): String = "SealedBackup(redacted)"
}

/** A backup ready to be fetched from [address], which only [code] opens. The address never holds the code. */
public data class BackupOffer(
    val address: String,
    val code: String,
) {
    override fun toString(): String = "BackupOffer(redacted)"
}

public interface BackupHost {
    /** Encrypts [text] with a new code. */
    public suspend fun seal(text: String): SealedBackup

    /**
     * Lets a phone on the same network fetch [backup], as often as it likes, until this is cancelled. [onReady] gets
     * the address, and [onTaken] is told each time.
     *
     * @throws BackupUnavailableException when no phone can reach this device.
     */
    public suspend fun offer(
        backup: SealedBackup,
        onReady: (address: String) -> Unit,
        onTaken: () -> Unit,
    )
}
