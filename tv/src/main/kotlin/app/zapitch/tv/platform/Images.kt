package app.zapitch.tv.platform

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowRgb565

private const val MEGABYTE = 1024L * 1024
private const val MEMORY_BYTES = 24 * MEGABYTE

// A fiftieth of the device's storage, within these. Android may clear it when space runs short.
private const val DISK_SHARE = 0.02
private const val MIN_DISK_BYTES = 64 * MEGABYTE
private const val MAX_DISK_BYTES = 256 * MEGABYTE

/** Posters and logos, within what a TV can spare. */
fun imageLoader(context: Context): ImageLoader =
    ImageLoader
        .Builder(context)
        .memoryCache { MemoryCache.Builder().maxSizeBytes(MEMORY_BYTES).build() }
        .diskCache {
            DiskCache
                .Builder()
                .directory(context.cacheDir.resolve("images"))
                .maxSizePercent(DISK_SHARE)
                .minimumMaxSizeBytes(MIN_DISK_BYTES)
                .maximumMaxSizeBytes(MAX_DISK_BYTES)
                .build()
        }.allowRgb565(true)
        .build()
