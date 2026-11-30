package app.zapitch.tv.platform

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowRgb565

private const val MEGABYTE = 1024L * 1024
private const val MEMORY_BYTES = 24 * MEGABYTE
private const val DISK_BYTES = 64 * MEGABYTE

/** Posters and logos, within what a TV can spare. */
fun imageLoader(context: Context): ImageLoader =
    ImageLoader
        .Builder(context)
        .memoryCache { MemoryCache.Builder().maxSizeBytes(MEMORY_BYTES).build() }
        .diskCache {
            DiskCache
                .Builder()
                .directory(context.cacheDir.resolve("images"))
                .maxSizeBytes(DISK_BYTES)
                .build()
        }.allowRgb565(true)
        .build()
