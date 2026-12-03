package app.zapitch.domain.model

/** What a provider needs to find a stream. [ref] can be a URL containing a login, so it's never printed. */
public data class StreamSpec(
    val ref: String,
    val headers: StreamHeaders = StreamHeaders(),
    /**
     * Where recordings are, for providers that say so per channel: an address with placeholders for the times. Lists
     * don't carry it; [app.zapitch.domain.port.RecordingAddresses] gives it when a recording is played.
     */
    val catchUp: String? = null,
) {
    override fun toString(): String = "StreamSpec(redacted)"
}

/** Request headers some servers insist on. */
public data class StreamHeaders(
    val userAgent: String? = null,
    val referrer: String? = null,
)

/** Where a stream can be played right now. The URL can be short-lived and contain the login. */
public data class StreamLocation(
    val url: String,
    val headers: StreamHeaders = StreamHeaders(),
) {
    override fun toString(): String = "StreamLocation(redacted)"
}
