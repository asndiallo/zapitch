package app.zapitch.tv.platform

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.security.MessageDigest

/** The SHA-256 fingerprints of the certificates this app is signed with, in lowercase hexadecimal. */
internal fun Context.signers(): Set<String> =
    PackageInfoCompat.getSignatures(packageManager, packageName).fingerprints()

/**
 * The fingerprints of the certificates an APK is signed with, or null where Android can't tell before installing it,
 * below Android 9. Android still refuses an update signed by another key then; it's only found out later.
 */
internal fun PackageManager.archiveSigners(path: String): Set<String>? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
    val info = getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return emptySet()
    return info.signingInfo
        ?.apkContentsSigners
        ?.toList()
        .orEmpty()
        .fingerprints()
}

private fun List<Signature>.fingerprints(): Set<String> =
    mapTo(mutableSetOf()) { signature ->
        MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
    }
