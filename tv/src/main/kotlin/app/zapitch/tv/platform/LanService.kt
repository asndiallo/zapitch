package app.zapitch.tv.platform

/** What this TV announces, each apart, so an older version of the other app doesn't take one for another. */
enum class LanService(
    /** As in the Mac's project.yml and TvBrowser.swift. */
    val type: String,
) {
    Copy("_zapitch._tcp"),
    Pair("_zapitch-pair._tcp"),
    Sync("_zapitch-sync._tcp"),
}
