package app.zapitch.data.guide

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.free
import kotlinx.cinterop.get
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.plus
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSource
import kotlinx.io.Source
import kotlinx.io.buffered
import platform.posix.memcpy
import platform.posix.memmove
import platform.zlib.MAX_WBITS
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_BUF_ERROR
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.inflateReset
import platform.zlib.z_stream

internal actual fun Source.gunzip(): Source = GzipSource(this).buffered()

/**
 * Inflates a gzip stream with the system's zlib, a part at a time, so a guide of hundreds of megabytes never sits in
 * memory whole. Parts joined one after another are read as one stream, as on the JVM.
 */
@OptIn(ExperimentalForeignApi::class)
private class GzipSource(
    private val upstream: Source,
) : RawSource {
    private val stream = nativeHeap.alloc<z_stream>()
    private val input = nativeHeap.allocArray<UByteVar>(BUFFER)
    private val output = nativeHeap.allocArray<UByteVar>(BUFFER)
    private val chunk = ByteArray(BUFFER)
    private var ended = false
    private var closed = false

    init {
        // 32 has zlib read the gzip header itself.
        val status = inflateInit2_(stream.ptr, MAX_WBITS + 32, ZLIB_VERSION, sizeOf<z_stream>().toInt())
        if (status != Z_OK) {
            free()
            throw IOException("Can't unzip")
        }
    }

    override fun readAtMostTo(
        sink: Buffer,
        byteCount: Long,
    ): Long {
        if (ended) return -1
        while (true) {
            if (stream.avail_in == 0u && !refill()) throw IOException("Unzipped file ends too soon")
            stream.next_out = output
            stream.avail_out = minOf(byteCount, BUFFER.toLong()).convert()
            val status = inflate(stream.ptr, Z_NO_FLUSH)
            val produced = minOf(byteCount, BUFFER.toLong()).toInt() - stream.avail_out.toInt()
            if (produced > 0) sink.write(output.readBytes(produced))
            when (status) {
                Z_OK, Z_BUF_ERROR -> Unit
                Z_STREAM_END -> if (!nextPart()) ended = true
                else -> throw IOException("Can't unzip")
            }
            if (produced > 0) return produced.toLong()
            if (ended) return -1
        }
    }

    /**
     * After a part's end, another may follow it. Anything else, such as the zeros some servers pad a file with, is
     * ignored, as the JVM's reader does.
     */
    private fun nextPart(): Boolean {
        if (!holds(2)) return false
        val next = stream.next_in ?: return false
        if (next[0] != GZIP_FIRST || next[1] != GZIP_SECOND) return false
        inflateReset(stream.ptr)
        return true
    }

    /** Whether at least [count] bytes are ready to inflate, reading more if needed, the unread ones kept first. */
    private fun holds(count: Int): Boolean {
        while (stream.avail_in.toInt() < count) {
            val kept = stream.avail_in.toInt()
            if (kept > 0) memmove(input, stream.next_in, kept.convert())
            val read = upstream.readAtMostTo(chunk, 0, BUFFER - kept)
            if (read <= 0) return false
            chunk.usePinned { memcpy(input + kept, it.addressOf(0), read.convert()) }
            stream.next_in = input
            stream.avail_in = (kept + read).convert()
        }
        return true
    }

    private fun refill(): Boolean {
        val read = upstream.readAtMostTo(chunk, 0, BUFFER)
        if (read <= 0) return false
        chunk.usePinned { memcpy(input, it.addressOf(0), read.convert()) }
        stream.next_in = input
        stream.avail_in = read.convert()
        return true
    }

    override fun close() {
        if (closed) return
        closed = true
        free()
        upstream.close()
    }

    private fun free() {
        inflateEnd(stream.ptr)
        nativeHeap.free(stream)
        nativeHeap.free(input)
        nativeHeap.free(output)
    }

    private companion object {
        const val BUFFER = 64 * 1024

        // What every gzip part starts with.
        val GZIP_FIRST: UByte = 0x1fu
        val GZIP_SECOND: UByte = 0x8bu
    }
}
