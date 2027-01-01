package app.zapitch.tv.platform

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import app.zapitch.data.update.ReleaseDownload
import app.zapitch.domain.model.AppRelease
import app.zapitch.domain.model.UpdateException
import app.zapitch.domain.port.UpdateInstaller
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Installs a release through Android's package installer, which shows its own confirmation: an app installed by hand
 * can't update itself silently, and shouldn't. Before that, the file must be Zapitch, newer than this build, and signed
 * with [certificate], the key releases are signed with.
 */
class PackageUpdateInstaller(
    context: Context,
    private val download: ReleaseDownload,
    private val certificate: String,
    private val io: CoroutineDispatcher,
) : UpdateInstaller {
    private val context = context.applicationContext
    private val folder = File(context.cacheDir, "updates")

    override suspend fun install(
        release: AppRelease,
        progress: (Float) -> Unit,
    ) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            openInstallPermission()
            throw UpdateException.NotAllowed()
        }
        // A download from an earlier attempt is never reused: it's checked again from scratch.
        withContext(io) { folder.deleteRecursively() }
        val apk = File(folder, "zapitch.apk")
        try {
            download.download(release.apk, apk, progress)
            withContext(io) { check(apk) }
            commit(withContext(io) { write(apk) })
        } finally {
            withContext(io) { folder.deleteRecursively() }
        }
    }

    private fun check(apk: File) {
        val manager = context.packageManager
        val archive = manager.getPackageArchiveInfo(apk.path, 0) ?: throw UpdateException.Corrupt()
        val installed = manager.getPackageInfo(context.packageName, 0)
        if (archive.packageName != context.packageName) throw UpdateException.Corrupt()
        if (PackageInfoCompat.getLongVersionCode(archive) <= PackageInfoCompat.getLongVersionCode(installed)) {
            throw UpdateException.NotNewer()
        }
        val signers = manager.archiveSigners(apk.path)
        if (signers != null && signers != setOf(certificate)) throw UpdateException.SignedByOther()
    }

    /** Copies the checked file into a session, so nothing can change it between the check and the install. */
    private fun write(apk: File): Int {
        val installer = context.packageManager.packageInstaller
        val params =
            PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apk.length())
            }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("zapitch.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
            }
        } catch (e: Exception) {
            installer.abandonSession(id)
            throw e
        }
        return id
    }

    /** Asks the TV to install, and waits for its answer. Zapitch closes as it installs, so success rarely returns. */
    private suspend fun commit(id: Int) {
        val installer = context.packageManager.packageInstaller
        val action = "${context.packageName}.UPDATE.$id"
        suspendCancellableCoroutine { continuation ->
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context,
                        intent: Intent,
                    ) {
                        when (
                            val status =
                                intent.getIntExtra(
                                    PackageInstaller.EXTRA_STATUS,
                                    PackageInstaller.STATUS_FAILURE,
                                )
                        ) {
                            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                                confirm(intent)
                            }

                            else -> {
                                context.unregisterReceiver(this)
                                if (status == PackageInstaller.STATUS_SUCCESS) {
                                    continuation.resume(Unit)
                                } else {
                                    continuation.resumeWithException(failure(status))
                                }
                            }
                        }
                    }
                }
            ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
            continuation.invokeOnCancellation {
                val _ = runCatching { context.unregisterReceiver(receiver) }
                val _ = runCatching { installer.abandonSession(id) }
            }
            // Mutable, because the installer adds its answer to it. It names this app, so nothing else receives it.
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val answer =
                PendingIntent.getBroadcast(
                    context,
                    id,
                    Intent(action).setPackage(context.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or mutable,
                )
            try {
                installer.openSession(id).use { it.commit(answer.intentSender) }
            } catch (_: Exception) {
                context.unregisterReceiver(receiver)
                installer.abandonSession(id)
                continuation.resumeWithException(UpdateException.Failed())
            }
        }
    }

    private fun confirm(intent: Intent) {
        val confirmation = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
        context.startActivity(confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun failure(status: Int): UpdateException =
        when (status) {
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateException.Declined()

            // What Android answers for an update signed with another key.
            PackageInstaller.STATUS_FAILURE_CONFLICT -> UpdateException.SignedByOther()

            else -> UpdateException.Failed()
        }

    /** Opens the TV's setting for this app; some TVs only have the general one. */
    private fun openInstallPermission() {
        val forThisApp =
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
        val general = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
        for (intent in listOf(forThisApp, general)) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
                continue
            }
        }
    }
}
