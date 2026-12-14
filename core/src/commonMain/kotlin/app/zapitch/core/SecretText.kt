package app.zapitch.core

/** One text that the system keeps encrypted, as it does logins. */
public interface SecretText {
    /** Null when there's none, or it can no longer be read. */
    public suspend fun read(): String?

    public suspend fun write(text: String)
}
