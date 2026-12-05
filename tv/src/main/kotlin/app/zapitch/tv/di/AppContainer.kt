package app.zapitch.tv.di

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.provider.Providers
import app.zapitch.data.sql.SqlCatalogReader
import app.zapitch.data.sql.SqlCatalogWriter
import app.zapitch.data.sql.SqlEventReader
import app.zapitch.data.sql.SqlFollowStore
import app.zapitch.data.sql.SqlGroupSelection
import app.zapitch.data.sql.SqlGuideReader
import app.zapitch.data.sql.SqlGuideWriter
import app.zapitch.data.sql.SqlPinStore
import app.zapitch.data.sql.SqlProfileStore
import app.zapitch.data.sql.SqlProgrammeReader
import app.zapitch.data.sql.SqlRecordingAddresses
import app.zapitch.data.sql.SqlReminderStore
import app.zapitch.data.sql.SqlSourceStore
import app.zapitch.data.sql.SqlTitleReader
import app.zapitch.data.sql.SqlTitleWriter
import app.zapitch.data.sql.SqlUserLibrary
import app.zapitch.data.sql.SqlWatchStore
import app.zapitch.data.update.GitHubReleases
import app.zapitch.data.update.ReleaseDownload
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.model.VersionName
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.OnDemandSource
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.ProfileStore
import app.zapitch.domain.port.SourceStore
import app.zapitch.domain.port.StreamLocator
import app.zapitch.domain.sports.FixtureBoard
import app.zapitch.domain.usecase.AddSource
import app.zapitch.domain.usecase.CatchUp
import app.zapitch.domain.usecase.ChangePin
import app.zapitch.domain.usecase.CheckForUpdate
import app.zapitch.domain.usecase.CheckPin
import app.zapitch.domain.usecase.EditSource
import app.zapitch.domain.usecase.GetTitleDetails
import app.zapitch.domain.usecase.LargeWork
import app.zapitch.domain.usecase.LoadTitles
import app.zapitch.domain.usecase.ObserveFixtures
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.RecoverPin
import app.zapitch.domain.usecase.RefreshGuide
import app.zapitch.domain.usecase.RefreshSource
import app.zapitch.domain.usecase.RefreshStaleSources
import app.zapitch.domain.usecase.RemoveSource
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.pairing.LanPairingHost
import app.zapitch.pairing.PairingPage
import app.zapitch.presentation.app.ActiveProfile
import app.zapitch.presentation.guide.GuideDownloads
import app.zapitch.presentation.guide.GuideNow
import app.zapitch.presentation.ondemand.TitleDownloads
import app.zapitch.presentation.pairing.PairingHost
import app.zapitch.presentation.sleep.SleepTimer
import app.zapitch.presentation.update.AppUpdates
import app.zapitch.tv.R
import app.zapitch.tv.platform.AppVersion
import app.zapitch.tv.platform.KeystoreAccountVault
import app.zapitch.tv.platform.KeystoreGuideAddresses
import app.zapitch.tv.platform.LocalNetwork
import app.zapitch.tv.platform.PackageUpdateInstaller
import app.zapitch.tv.platform.Pbkdf2PinHasher
import app.zapitch.tv.platform.PreferencesPlaybackSettings
import app.zapitch.tv.platform.PreferencesUpdates
import app.zapitch.tv.platform.signers
import app.zapitch.tv.ui.signin.label
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn
import java.util.concurrent.TimeUnit

/** The composition root: the only place that knows concrete implementations. */
class AppContainer(
    context: Context,
) {
    private val io = Dispatchers.IO

    /** Outlives any screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db = ZapitchDatabase(AndroidSqliteDriver(ZapitchDatabase.Schema, context, "zapitch.db"))
    private val http = httpClient()
    private val providers = Providers(http, io)

    val clock = Clock(System::currentTimeMillis)
    val vault: AccountVault = KeystoreAccountVault(context, io)
    val guideAddresses: GuideAddresses = KeystoreGuideAddresses(context, io)
    val sources: SourceStore = SqlSourceStore(db, io)
    val profiles: ProfileStore = SqlProfileStore(db, io)
    val playbackSettings: PlaybackSettingsStore = PreferencesPlaybackSettings(context)
    val streamLocator: StreamLocator = providers
    val onDemand: OnDemandSource = providers
    val version: AppVersion =
        context.packageManager.getPackageInfo(context.packageName, 0).let {
            AppVersion(it.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(it))
        }
    val fixtureBoard = FixtureBoard()
    val activeProfile = ActiveProfile()
    val sleepTimer = SleepTimer(clock, scope)
    val pairingHost: PairingHost = LanPairingHost(pairingPage(context), io, LocalNetwork(context)::address)

    private val work = LargeWork()
    val refreshSource = RefreshSource(providers, SqlCatalogWriter(db, io), vault, clock, work)
    val refreshStaleSources = RefreshStaleSources(sources, refreshSource, clock)
    val addSource = AddSource(providers, sources, profiles, vault, refreshSource)
    private val titleWriter = SqlTitleWriter(db, io)
    val loadTitles = LoadTitles(providers, titleWriter, vault, clock, work)
    val titleDownloads = TitleDownloads(loadTitles, scope)
    val guideDownloads =
        GuideDownloads(
            RefreshGuide(providers, SqlGuideWriter(db, io), vault, clock, guideAddresses, providers, work),
            playbackSettings,
            scope,
        )
    val titleDetails = GetTitleDetails(providers, vault, titleWriter)
    val editSource = EditSource(providers, sources, vault, refreshSource)
    val catchUp =
        CatchUp(providers, SqlProgrammeReader(db, io), SqlRecordingAddresses(db, io), vault, playbackSettings, clock)
    val removeSource = RemoveSource(sources, vault, guideAddresses)

    private val pins = SqlPinStore(db, io)
    private val pinHasher = Pbkdf2PinHasher()
    val checkPin = CheckPin(pins, pinHasher, clock)
    val changePin = ChangePin(pins, pinHasher)
    val recoverPin = RecoverPin(vault, pins)

    /** Null in a build that doesn't take releases: a trial build, or one signed with someone's own key. */
    val updates: AppUpdates? = updates(context)

    fun servicesFor(profile: ProfileId): ProfileServices {
        val catalog = SqlCatalogReader(db, profile, io)
        val library = SqlUserLibrary(db, profile, io)
        val guide = SqlGuideReader(db, profile, io)
        return ProfileServices(
            catalog = catalog,
            library = library,
            groups = SqlGroupSelection(db, profile, io),
            observeStations = ObserveStations(catalog, library, playbackSettings),
            toggleFavorite = ToggleFavorite(library),
            titles = SqlTitleReader(db, profile, io),
            watch = SqlWatchStore(db, profile, io),
            guide = guide,
            guideNow = GuideNow(guide, clock),
            follows = SqlFollowStore(db, profile, io),
            reminders = SqlReminderStore(db, profile, io),
            fixtures =
                ObserveFixtures(SqlEventReader(db, profile, io), Dispatchers.Default)()
                    .shareIn(scope, SharingStarted.WhileSubscribed(FIXTURES_KEPT_MILLIS), replay = 1),
        )
    }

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

    private fun updates(context: Context): AppUpdates? {
        val releases = context.getString(R.string.update_releases)
        val certificate = context.getString(R.string.update_certificate)
        if (releases.isBlank() || certificate !in context.signers()) return null
        val preferences = PreferencesUpdates(context)
        return AppUpdates(
            CheckForUpdate(GitHubReleases(http, releases, io), preferences, VersionName.parse(version.name), clock),
            PackageUpdateInstaller(context, ReleaseDownload(http, io), certificate, io),
            preferences,
            scope,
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

    private companion object {
        const val FIXTURES_KEPT_MILLIS = 60_000L
    }
}
