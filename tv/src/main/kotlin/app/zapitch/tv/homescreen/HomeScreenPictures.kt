package app.zapitch.tv.homescreen

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import java.io.File
import java.util.UUID

/**
 * Small copies of posters, which the home screen shows. It's given these rather than their addresses: some are on the
 * provider's own server, whose address stays in the app.
 */
internal class HomeScreenPictures(
    private val context: Context,
) {
    private val folder = folder(context)

    /** Null when it can't be had, and the home screen then shows the title's name alone. */
    suspend fun keep(
        address: String,
        wide: Boolean,
    ): Uri? {
        val request =
            ImageRequest
                .Builder(context)
                .data(address)
                .size(if (wide) WIDE else NARROW, if (wide) WIDE * 9 / 16 else NARROW * 3 / 2)
                .scale(Scale.FILL)
                .precision(Precision.INEXACT)
                // Its pixels are read, which a hardware one doesn't allow.
                .allowHardware(false)
                .build()
        val bitmap =
            SingletonImageLoader
                .get(context)
                .execute(request)
                .image
                ?.toBitmap() ?: return null
        folder.mkdirs()
        val name = UUID.randomUUID().toString()
        folder.resolve(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        return Uri
            .Builder()
            .scheme(ContentResolver.SCHEME_CONTENT)
            .authority("${context.packageName}.pictures")
            .appendPath(name)
            .build()
    }

    fun dropAllBut(used: Collection<Uri>) {
        val names = used.mapNotNull { it.lastPathSegment }.toSet()
        folder
            .listFiles()
            .orEmpty()
            .filter { it.name !in names }
            .forEach { it.delete() }
    }

    companion object {
        private const val WIDE = 640
        private const val NARROW = 320
        private const val QUALITY = 85

        fun folder(context: Context): File = context.filesDir.resolve("home-screen")
    }
}
