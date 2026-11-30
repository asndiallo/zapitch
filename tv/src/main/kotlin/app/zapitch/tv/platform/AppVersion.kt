package app.zapitch.tv.platform

data class AppVersion(
    val name: String,
    /** Tells builds apart that have the same name. */
    val build: Long,
)
