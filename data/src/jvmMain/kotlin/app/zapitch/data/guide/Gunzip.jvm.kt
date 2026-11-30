package app.zapitch.data.guide

import kotlinx.io.Source
import kotlinx.io.asInputStream
import kotlinx.io.asSource
import kotlinx.io.buffered
import java.util.zip.GZIPInputStream

internal actual fun Source.gunzip(): Source = GZIPInputStream(asInputStream()).asSource().buffered()
