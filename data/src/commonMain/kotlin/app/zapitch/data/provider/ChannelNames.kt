package app.zapitch.data.provider

internal object ChannelNames {
    /** Providers add fake channels such as "##### SPORTS #####" as visual headings. */
    fun isHeading(name: String): Boolean = name.startsWith("##") || name.endsWith("##")

    fun isUsable(name: String): Boolean = name.isNotEmpty() && !isHeading(name)
}
