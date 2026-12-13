package app.zapitch.presentation.backup

/** No device on the network can reach this one, for example because there is no network. */
public class BackupUnavailableException : Exception("backup unavailable")

/** A backup ready to be fetched from [address], which only [code] opens. The address never holds the code. */
public data class BackupOffer(
    val address: String,
    val code: String,
) {
    override fun toString(): String = "BackupOffer(redacted)"
}

public fun interface BackupHost {
    /**
     * Encrypts what [text] gives with a new code and lets a phone on the same network fetch it, as often as it likes,
     * until this is cancelled. [onTaken] is told each time.
     *
     * @throws BackupUnavailableException when no phone can reach this device.
     */
    public suspend fun offer(
        text: suspend () -> String,
        onReady: (BackupOffer) -> Unit,
        onTaken: () -> Unit,
    )
}
