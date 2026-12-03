package app.zapitch.data.m3u

/**
 * How a playlist says where a channel's recordings are. Tags can be on each entry or once on the `#EXTM3U` line for
 * all of them; an entry's own win.
 */
internal data class M3uCatchUpTags(
    /** `default`, `append`, `shift`, `flussonic` or `xc`, in lowercase. */
    val type: String,
    val source: String?,
    val days: Int,
) {
    companion object {
        private const val DEFAULT_DAYS = 1

        /** Null when the entry has no recordings. */
        fun of(
            entry: Map<String, String>,
            header: Map<String, String>,
        ): M3uCatchUpTags? {
            fun tag(name: String): String? = (entry[name] ?: header[name])?.trim()?.ifEmpty { null }
            val source = tag("catchup-source")
            val shiftDays = tag("timeshift") ?: tag("tvg-rec")
            val type =
                (tag("catchup") ?: tag("catchup-type"))?.lowercase()
                    ?: when {
                        source != null -> "default"
                        shiftDays != null -> "shift"
                        else -> return null
                    }
            val days = (tag("catchup-days") ?: shiftDays)?.toIntOrNull() ?: DEFAULT_DAYS
            if (days <= 0) return null
            return M3uCatchUpTags(type, source, days)
        }
    }
}
