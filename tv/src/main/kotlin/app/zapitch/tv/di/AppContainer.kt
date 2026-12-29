package app.zapitch.tv.di

import android.content.Context
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import app.zapitch.core.Core
import app.zapitch.core.Platform
import app.zapitch.data.update.GitHubReleases
import app.zapitch.data.update.ReleaseDownload
import app.zapitch.domain.model.VersionName
import app.zapitch.domain.port.Clock
import app.zapitch.domain.usecase.CheckForUpdate
import app.zapitch.domain.usecase.UpdateHomeScreen
import app.zapitch.pairing.BackupPage
import app.zapitch.pairing.LanBackupHost
import app.zapitch.pairing.LanPairHost
import app.zapitch.pairing.LanPairingHost
import app.zapitch.pairing.LanRestoreHost
import app.zapitch.pairing.LanSyncHost
import app.zapitch.pairing.PairingPage
import app.zapitch.pairing.RestorePage
import app.zapitch.presentation.app.AskedToWatch
import app.zapitch.presentation.backup.BackupHost
import app.zapitch.presentation.pairing.PairingHost
import app.zapitch.presentation.pairing.SignInSubmission
import app.zapitch.presentation.sync.PairHost
import app.zapitch.presentation.sync.SyncHost
import app.zapitch.presentation.update.AppUpdates
import app.zapitch.tv.R
import app.zapitch.tv.homescreen.HomeScreenPictures
import app.zapitch.tv.homescreen.WatchNextRow
import app.zapitch.tv.platform.AppVersion
import app.zapitch.tv.platform.KeystoreAccountVault
import app.zapitch.tv.platform.KeystoreGuideAddresses
import app.zapitch.tv.platform.KeystoreSecret
import app.zapitch.tv.platform.LanService
import app.zapitch.tv.platform.LocalNetwork
import app.zapitch.tv.platform.NsdAdvertiser
import app.zapitch.tv.platform.PackageUpdateInstaller
import app.zapitch.tv.platform.Pbkdf2PinHasher
import app.zapitch.tv.platform.PreferencesUpdates
import app.zapitch.tv.platform.playbackSettings
import app.zapitch.tv.platform.signers
import app.zapitch.tv.ui.signin.label
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * The Android app's composition root: what only Android has, on top of the [Core] every platform shares. The only
 * place that names Android's implementations.
 */
class AppContainer(
    context: Context,
) {
    private val io = Dispatchers.IO
    private val http = httpClient()

    val core =
        Core(
            Platform(
                database = appDatabaseDriver(context),
                http = http,
                vault = KeystoreAccountVault(context, io),
                guideAddresses = KeystoreGuideAddresses(context, io),
                pairedDevices = KeystoreSecret(context, io, "devices"),
                playbackSettings = context.playbackSettings(),
                pinHasher = Pbkdf2PinHasher(),
                io = io,
                clock = Clock(System::currentTimeMillis),
            ),
        )

    init {
        core.scope.launch { core.forgetRemovedProfiles() }
    }

    val askedToWatch = AskedToWatch()
    private val homeScreen = WatchNextRow(context, HomeScreenPictures(context), io)
    val hasHomeScreenRow: Boolean by lazy { homeScreen.exists }
    private val updateHomeScreen =
        UpdateHomeScreen(homeScreen, core.profiles, core.playbackSettings) { core.servicesFor(it).watch }

    private var showing: Job? = null

    /** Outlives the screen that was left. One at a time, or two could each add the same title. */
    fun showOnHomeScreen() {
        val before = showing
        showing =
            core.scope.launch {
                before?.cancelAndJoin()
                updateHomeScreen(core.activeProfile.id.value)
            }
    }

    val version: AppVersion =
        context.packageManager.getPackageInfo(context.packageName, 0).let {
            AppVersion(it.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(it))
        }
    private val network = LocalNetwork(context)
    val pairingHost: PairingHost<SignInSubmission> = LanPairingHost(pairingPage(context), io, network::address)
    val backupHost: BackupHost = LanBackupHost(backupPage(context), io, network::address)

    /** Gives the text of a backup. */
    val restoreHost: PairingHost<String> = LanRestoreHost(restorePage(context), io, network::address)
    val pairHost: PairHost =
        LanPairHost(io, NsdAdvertiser(context, LanService.Pair), core.pairedDevices, Build.MODEL, network::address)
    val syncHost: SyncHost =
        LanSyncHost(
            io,
            NsdAdvertiser(context, LanService.Sync),
            core.pairedDevices,
            core.syncTalk,
            network.addresses(),
        )

    /** Null in a build that doesn't take releases: a trial build, or one signed with someone's own key. */
    val updates: AppUpdates? = updates(context)

    private fun pairingPage(context: Context) =
        PairingPage(
            title = context.getString(R.string.pairing_page_title),
            loading = context.getString(R.string.pairing_page_loading),
            send = context.getString(R.string.pairing_page_send),
            sent = context.getString(R.string.pairing_page_sent),
            failed = context.getString(R.string.pairing_page_failed),
            methodLabel = { context.getString(it.label) },
            fieldLabel = { context.getString(it.label) },
        )

    private fun backupPage(context: Context) =
        BackupPage(
            title = context.getString(R.string.backup_page_title),
            explanation = context.getString(R.string.backup_page_explanation),
            save = context.getString(R.string.backup_page_save),
        )

    private fun restorePage(context: Context) =
        RestorePage(
            title = context.getString(R.string.restore_page_title),
            loading = context.getString(R.string.restore_page_loading),
            file = context.getString(R.string.restore_page_file),
            code = context.getString(R.string.restore_page_code),
            send = context.getString(R.string.pairing_page_send),
            sent = context.getString(R.string.restore_page_sent),
            wrongCode = context.getString(R.string.restore_page_wrong_code),
            wrongFile = context.getString(R.string.restore_page_wrong_file),
            failed = context.getString(R.string.pairing_page_failed),
        )

    private fun updates(context: Context): AppUpdates? {
        val releases = context.getString(R.string.update_releases)
        val certificate = context.getString(R.string.update_certificate)
        if (releases.isBlank() || certificate !in context.signers()) return null
        val preferences = PreferencesUpdates(context)
        return AppUpdates(
            CheckForUpdate(
                GitHubReleases(http, releases, io),
                preferences,
                VersionName.parse(version.name),
                core.clock,
            ),
            PackageUpdateInstaller(context, ReleaseDownload(http, io), certificate, io),
            preferences,
            core.scope,
        )
    }

    private fun httpClient() =
        HttpClient(OkHttp) {
            engine {
                config {
                    connectTimeout(8, TimeUnit.SECONDS)
                    readTimeout(60, TimeUnit.SECONDS)
                }
            }
        }
}
