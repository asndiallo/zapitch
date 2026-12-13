package app.zapitch.pairing

import kotlinx.serialization.Serializable

/** The wording of the phone's page for restoring a backup, supplied by the platform so it can be translated. */
@Serializable
public class RestorePage(
    public val title: String,
    /** Shown until the page is ready, so it must also make sense if it never is. */
    public val loading: String,
    public val file: String,
    public val code: String,
    public val send: String,
    public val sent: String,
    public val wrongCode: String,
    public val wrongFile: String,
    public val failed: String,
)
