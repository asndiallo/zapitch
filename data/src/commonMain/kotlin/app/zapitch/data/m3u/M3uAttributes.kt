package app.zapitch.data.m3u

/**
 * Reads the `key="value"` attributes of an `#EXTINF` line. Scanned by hand, because it runs for every entry of a
 * playlist, and Android keeps native memory for every regular-expression match.
 */
internal class M3uAttributes private constructor(
    /** Keys in lowercase; a later attribute with the same key wins. */
    val values: Map<String, String>,
    /** The line with every attribute taken out. */
    val rest: String,
) {
    companion object {
        fun of(info: String): M3uAttributes {
            val values = HashMap<String, String>()
            val rest = StringBuilder(info.length)
            var i = 0
            while (i < info.length) {
                var keyEnd = i
                while (keyEnd < info.length && isKeyChar(info[keyEnd])) keyEnd++
                val valueEnd = if (keyEnd > i) valueEnd(info, keyEnd) else -1
                if (valueEnd < 0) {
                    // No attribute starts anywhere in this key, so the scan resumes after it.
                    val next = maxOf(keyEnd, i + 1)
                    rest.append(info, i, next)
                    i = next
                } else {
                    values[info.substring(i, keyEnd).lowercase()] = info.substring(keyEnd + 2, valueEnd).trim()
                    i = valueEnd + 1
                }
            }
            return M3uAttributes(values, rest.toString())
        }

        /** The closing quote of a value that starts with `="` at [equals], or -1. */
        private fun valueEnd(
            info: String,
            equals: Int,
        ): Int {
            if (equals + 1 >= info.length || info[equals] != '=' || info[equals + 1] != '"') return -1
            return info.indexOf('"', equals + 2)
        }

        private fun isKeyChar(c: Char): Boolean =
            c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_' || c == '-'
    }
}
