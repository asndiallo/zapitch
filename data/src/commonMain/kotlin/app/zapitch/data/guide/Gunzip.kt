package app.zapitch.data.guide

import kotlinx.io.Source

private val gzipStart = listOf(0x1f.toByte(), 0x8b.toByte())

/** Many guides are compressed files, which a server doesn't say is an encoding, so it's told by how they begin. */
internal fun Source.unzipped(): Source {
    val start = peek()
    val isZipped = start.request(2) && gzipStart.all { it == start.readByte() }
    return if (isZipped) gunzip() else this
}

internal expect fun Source.gunzip(): Source
