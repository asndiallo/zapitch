package app.zapitch.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.inMemoryDriver
import app.zapitch.data.db.ZapitchDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import platform.zlib.MAX_WBITS
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_DEFAULT_COMPRESSION
import platform.zlib.Z_DEFAULT_STRATEGY
import platform.zlib.Z_DEFLATED
import platform.zlib.Z_FINISH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.deflate
import platform.zlib.deflateBound
import platform.zlib.deflateEnd
import platform.zlib.deflateInit2_
import platform.zlib.z_stream

actual fun memoryDriver(): SqlDriver = inMemoryDriver(ZapitchDatabase.Schema)

/** Native tests run in the module's directory. */
actual fun sample(path: String): String =
    SystemFileSystem.source(Path("src/commonTest/resources/$path")).buffered().use { it.readString() }

@OptIn(ExperimentalForeignApi::class)
actual fun gzip(bytes: ByteArray): ByteArray =
    memScoped {
        val stream = alloc<z_stream>()
        // 16 has zlib write a gzip header and trailer.
        val level = Z_DEFAULT_COMPRESSION
        check(
            deflateInit2_(
                stream.ptr,
                level,
                Z_DEFLATED,
                MAX_WBITS + 16,
                8,
                Z_DEFAULT_STRATEGY,
                ZLIB_VERSION,
                sizeOf<z_stream>().toInt(),
            ) ==
                Z_OK,
        )
        val size = deflateBound(stream.ptr, bytes.size.convert()).toInt()
        val output = allocArray<UByteVar>(size)
        bytes.usePinned { input ->
            stream.next_in = if (bytes.isEmpty()) null else input.addressOf(0).reinterpret()
            stream.avail_in = bytes.size.convert()
            stream.next_out = output
            stream.avail_out = size.convert()
            check(deflate(stream.ptr, Z_FINISH) == Z_STREAM_END)
        }
        deflateEnd(stream.ptr)
        output.readBytes(size - stream.avail_out.toInt())
    }
