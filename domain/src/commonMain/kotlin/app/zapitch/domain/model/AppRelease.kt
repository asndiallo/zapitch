package app.zapitch.domain.model

/** A published version of Zapitch. */
public data class AppRelease(
    val version: VersionName,
    /** The first paragraph of its notes: what's new, in a sentence. */
    val summary: String,
    val apk: ReleaseFile,
)

public data class ReleaseFile(
    val url: String,
    val bytes: Long,
    /** In lowercase hexadecimal. A download that doesn't match it is thrown away. */
    val sha256: String,
)
