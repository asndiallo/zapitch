package app.zapitch.tv.homescreen

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.FileNotFoundException
import java.util.UUID

/** Hands the pictures of [HomeScreenPictures] to the TV's home screen, and nothing else. */
class HomeScreenPictureProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(
        uri: Uri,
        mode: String,
    ): ParcelFileDescriptor {
        // Only a name this app gave, so no path leads out of the folder.
        val name =
            uri.lastPathSegment?.takeIf { name -> runCatching { UUID.fromString(name).toString() }.getOrNull() == name }
                ?: throw FileNotFoundException()
        val file = HomeScreenPictures.folder(requireNotNull(context)).resolve(name)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri) = "image/jpeg"

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ) = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ) = null

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ) = 0

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ) = 0
}
