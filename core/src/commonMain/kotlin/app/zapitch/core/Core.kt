package app.zapitch.core

import app.zapitch.data.db.ZapitchDatabase
import app.zapitch.data.provider.Providers
import app.zapitch.data.sql.NotedAccountVault
import app.zapitch.data.sql.NotedGuideAddresses
import app.zapitch.data.sql.NotedPlaybackSettings
import app.zapitch.data.sql.SqlCatalogReader
import app.zapitch.data.sql.SqlCatalogWriter
import app.zapitch.data.sql.SqlEventReader
import app.zapitch.data.sql.SqlFollowStore
import app.zapitch.data.sql.SqlGroupSelection
import app.zapitch.data.sql.SqlGuideReader
import app.zapitch.data.sql.SqlGuideWriter
import app.zapitch.data.sql.SqlPinStore
import app.zapitch.data.sql.SqlProfileCopies
import app.zapitch.data.sql.SqlProfileStore
import app.zapitch.data.sql.SqlProgrammeReader
import app.zapitch.data.sql.SqlRecordingAddresses
import app.zapitch.data.sql.SqlReminderStore
import app.zapitch.data.sql.SqlRemovedProfiles
import app.zapitch.data.sql.SqlSharedSources
import app.zapitch.data.sql.SqlSimilarTitles
import app.zapitch.data.sql.SqlSourceStore
import app.zapitch.data.sql.SqlSyncStore
import app.zapitch.data.sql.SqlTitleDetailsStore
import app.zapitch.data.sql.SqlTitleReader
import app.zapitch.data.sql.SqlTitleWriter
import app.zapitch.data.sql.SqlTopicSearch
import app.zapitch.data.sql.SqlUserLibrary
import app.zapitch.data.sql.SqlWatchStore
import app.zapitch.domain.model.ProfileId
import app.zapitch.domain.port.AccountVault
import app.zapitch.domain.port.Clock
import app.zapitch.domain.port.GuideAddresses
import app.zapitch.domain.port.OnDemandSource
import app.zapitch.domain.port.PairedDevices
import app.zapitch.domain.port.PlaybackSettingsStore
import app.zapitch.domain.port.ProfileStore
import app.zapitch.domain.port.RemovedProfiles
import app.zapitch.domain.port.SourceStore
import app.zapitch.domain.port.StreamLocator
import app.zapitch.domain.sports.FixtureBoard
import app.zapitch.domain.usecase.AddSource
import app.zapitch.domain.usecase.BringSources
import app.zapitch.domain.usecase.CatchUp
import app.zapitch.domain.usecase.ChangePin
import app.zapitch.domain.usecase.CheckPin
import app.zapitch.domain.usecase.EditSource
import app.zapitch.domain.usecase.FindByTopic
import app.zapitch.domain.usecase.FindSimilarTitles
import app.zapitch.domain.usecase.ForgetRemovedProfiles
import app.zapitch.domain.usecase.GatherChanges
import app.zapitch.domain.usecase.GatherCopy
import app.zapitch.domain.usecase.GetTitleDetails
import app.zapitch.domain.usecase.LargeWork
import app.zapitch.domain.usecase.LoadTitles
import app.zapitch.domain.usecase.MergeChanges
import app.zapitch.domain.usecase.ObserveFixtures
import app.zapitch.domain.usecase.ObserveStations
import app.zapitch.domain.usecase.RecoverPin
import app.zapitch.domain.usecase.RefreshGuide
import app.zapitch.domain.usecase.RefreshSource
import app.zapitch.domain.usecase.RefreshSources
import app.zapitch.domain.usecase.RemoveSource
import app.zapitch.domain.usecase.RestoreProfiles
import app.zapitch.domain.usecase.SuggestTitles
import app.zapitch.domain.usecase.ToggleFavorite
import app.zapitch.presentation.app.ActiveProfile
import app.zapitch.presentation.backup.BackupContent
import app.zapitch.presentation.guide.GuideDownloads
import app.zapitch.presentation.guide.GuideNow
import app.zapitch.presentation.ondemand.TitleDownloads
import app.zapitch.presentation.sleep.SleepTimer
import app.zapitch.presentation.source.ChannelDownloads
import app.zapitch.presentation.source.LoadArrivals
import app.zapitch.presentation.sync.SyncTalk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext

/**
 * The composition root every platform shares: it names the implementations that aren't a platform's own, and builds
 * them on what [platform] gives. A platform's own container adds only what it alone has.
 */
public class Core(
    platform: Platform,
) {
    private val io = platform.io

    /** Outlives any screen. */
    public val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db = ZapitchDatabase(platform.database)
    private val providers = Providers(platform.http, io)

    public val clock: Clock = platform.clock
    public val vault: AccountVault = NotedAccountVault(platform.vault, db, io)
    public val guideAddresses: GuideAddresses = NotedGuideAddresses(platform.guideAddresses, db, io)
    public val playbackSettings: PlaybackSettingsStore =
        NotedPlaybackSettings(platform.playbackSettings, db, scope, io)
    public val sources: SourceStore = SqlSourceStore(db, io)
    public val profiles: ProfileStore = SqlProfileStore(db, io, CopyText.OfProfile)
    public val streamLocator: StreamLocator = providers
    public val onDemand: OnDemandSource = providers
    public val fixtureBoard: FixtureBoard = FixtureBoard()
    public val activeProfile: ActiveProfile = ActiveProfile()
    public val sleepTimer: SleepTimer = SleepTimer(clock, scope)

    private val work = LargeWork()
    public val refreshSource: RefreshSource = RefreshSource(providers, SqlCatalogWriter(db, io), vault, clock, work)
    public val refreshSources: RefreshSources = RefreshSources(sources, refreshSource, clock)
    public val channelDownloads: ChannelDownloads = ChannelDownloads(refreshSources, scope)
    public val addSource: AddSource = AddSource(providers, sources, profiles, vault, refreshSource)
    private val titleWriter = SqlTitleWriter(db, io)
    public val loadTitles: LoadTitles = LoadTitles(providers, titleWriter, vault, clock, work)
    public val titleDownloads: TitleDownloads = TitleDownloads(loadTitles, scope)
    private val refreshGuide =
        RefreshGuide(providers, SqlGuideWriter(db, io), vault, clock, guideAddresses, providers, work)
    public val guideDownloads: GuideDownloads = GuideDownloads(refreshGuide, playbackSettings, scope)
    public val loadArrivals: LoadArrivals =
        LoadArrivals(refreshSources, refreshGuide, channelDownloads, guideDownloads)
    public val titleDetails: GetTitleDetails =
        GetTitleDetails(providers, vault, titleWriter, SqlTitleDetailsStore(db, io), clock)
    public val editSource: EditSource = EditSource(providers, sources, vault, refreshSource)
    public val catchUp: CatchUp =
        CatchUp(providers, SqlProgrammeReader(db, io), SqlRecordingAddresses(db, io), vault, playbackSettings, clock)
    public val removeSource: RemoveSource = RemoveSource(sources, vault, guideAddresses)

    private val sharedSources = SqlSharedSources(db, io)
    private val copies = SqlProfileCopies(db, io)
    public val removedProfiles: RemovedProfiles = SqlRemovedProfiles(db, CopyText.OfProfile, copies, io)

    /** For each start of the app. */
    public val forgetRemovedProfiles: ForgetRemovedProfiles = ForgetRemovedProfiles(removedProfiles, clock)
    private val bringSources = BringSources(sources, vault, guideAddresses, refreshSource, removeSource)
    public val gatherCopy: GatherCopy =
        GatherCopy(sources, vault, guideAddresses, copies, playbackSettings, sharedSources)
    public val restoreProfiles: RestoreProfiles =
        RestoreProfiles(bringSources, copies, profiles, playbackSettings, sharedSources)

    private val syncStore = SqlSyncStore(db, io, CopyText.OfProfile)
    public val pairedDevices: PairedDevices = StoredPairedDevices(platform.pairedDevices)
    public val syncTalk: SyncTalk =
        DeviceTalk(
            syncStore,
            GatherChanges(syncStore, vault, guideAddresses, playbackSettings),
            MergeChanges(syncStore, sources, vault, guideAddresses, removeSource, platform.playbackSettings),
            Dispatchers.Default,
        )

    /** What a backup of this device holds, before it's encrypted. */
    public suspend fun gatherBackup(): BackupContent =
        withContext(io) {
            val copy = gatherCopy()
            BackupContent(CopyText.of(copy), copy.leftOut, isEmpty = copy.profiles.isEmpty())
        }

    private val pins = SqlPinStore(db, io)
    public val checkPin: CheckPin = CheckPin(pins, platform.pinHasher, clock)
    public val changePin: ChangePin = ChangePin(pins, platform.pinHasher)
    public val recoverPin: RecoverPin = RecoverPin(vault, pins)

    public fun servicesFor(profile: ProfileId): ProfileServices {
        val catalog = SqlCatalogReader(db, profile, io)
        val library = SqlUserLibrary(db, profile, io)
        val guide = SqlGuideReader(db, profile, io)
        val titles = SqlTitleReader(db, profile, io)
        val watch = SqlWatchStore(db, profile, io)
        val similar = SqlSimilarTitles(db, profile, io)
        val findSimilar = FindSimilarTitles(titles, similar)
        return ProfileServices(
            catalog = catalog,
            library = library,
            groups = SqlGroupSelection(db, profile, io),
            observeStations = ObserveStations(catalog, library, playbackSettings),
            toggleFavorite = ToggleFavorite(library),
            titles = titles,
            watch = watch,
            findSimilar = findSimilar,
            suggest = SuggestTitles(watch, titles, similar, findSimilar, Dispatchers.Default),
            findByTopic = FindByTopic(titles, SqlTopicSearch(db, profile, clock, io)),
            guide = guide,
            guideNow = GuideNow(guide, clock),
            follows = SqlFollowStore(db, profile, io),
            reminders = SqlReminderStore(db, profile, io),
            fixtures =
                ObserveFixtures(SqlEventReader(db, profile, io), Dispatchers.Default)()
                    .shareIn(scope, SharingStarted.WhileSubscribed(FIXTURES_KEPT_MILLIS), replay = 1),
        )
    }

    private companion object {
        const val FIXTURES_KEPT_MILLIS = 60_000L
    }
}
