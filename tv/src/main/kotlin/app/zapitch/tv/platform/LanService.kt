package app.zapitch.tv.platform

/** What this TV announces, each apart. "_zapitch._tcp" was a copy, until 0.12. */
enum class LanService(
    /** As in the Mac's project.yml and TvBrowser.swift. */
    val type: String,
) {
    Pair("_zapitch-pair._tcp"),
    Sync("_zapitch-sync._tcp"),
}
