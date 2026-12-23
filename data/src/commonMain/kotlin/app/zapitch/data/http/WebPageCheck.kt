package app.zapitch.data.http

import kotlinx.io.Source

private val webPageStarts = listOf("<!doctype html", "<html")
private val longestStart = webPageStarts.maxOf { it.length }

/** Leading blank space a page may have, past which it is taken not to be one. */
private const val MAX_LEADING_BYTES = 256

/**
 * Whether the body is an HTML page, read without consuming it. Only the first bytes are looked at, so the cost is the
 * same for a channel list of any size. XMLTV, M3U and JSON never start this way.
 */
internal fun Source.startsLikeWebPage(): Boolean {
    val peek = peek()
    val start = StringBuilder(longestStart)
    var skipped = 0
    while (start.length < longestStart && peek.request(1)) {
        val byte = peek.readByte().toInt() and BYTE_MASK
        // A byte order mark or blank space can come before the markup.
        if (start.isEmpty() && (byte > ASCII_MAX || byte.toChar().isWhitespace())) {
            if (++skipped > MAX_LEADING_BYTES) return false
            continue
        }
        start.append(byte.toChar().lowercaseChar())
    }
    val text = start.toString()
    return webPageStarts.any { text.startsWith(it) }
}

private const val BYTE_MASK = 0xFF
private const val ASCII_MAX = 0x7F
