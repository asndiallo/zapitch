package app.zapitch.data.m3u

/**
 * Playlists have no channel ids, and their URLs can change daily. Ids come from what stays the same, so favorites
 * survive a refresh. Repeated channels are told apart by order.
 */
internal class StableIds {
    private val seen = HashMap<String, Int>()

    fun idOf(entry: M3uEntry): Long {
        val key = listOf(entry.groups.joinToString(";"), entry.guideId.orEmpty(), entry.name).joinToString("\u0000")
        val occurrence = (seen[key] ?: 0).also { seen[key] = it + 1 }
        return hash("$key\u0000$occurrence")
    }

    /** 64-bit FNV-1a, kept positive. */
    private fun hash(text: String): Long {
        var value = OFFSET_BASIS
        for (byte in text.encodeToByteArray()) {
            value = (value xor (byte.toLong() and BYTE_MASK)) * PRIME
        }
        return value and Long.MAX_VALUE
    }

    private companion object {
        const val OFFSET_BASIS = -3750763034362895579L
        const val PRIME = 1099511628211L
        const val BYTE_MASK = 0xFFL
    }
}
