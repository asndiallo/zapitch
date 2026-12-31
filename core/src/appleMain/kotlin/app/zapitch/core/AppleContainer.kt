package app.zapitch.core

import app.zapitch.core.player.KeptStream
import app.zapitch.core.player.KeptStreams
import app.zapitch.core.player.LivePlayback
import app.zapitch.core.player.LiveStreamPlayer
import app.zapitch.core.player.TitlePlayback
import app.zapitch.core.player.TitlePlayer
import app.zapitch.core.player.TitleWatch
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.Episode
import app.zapitch.domain.model.PlayableKey
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.Section
import app.zapitch.domain.model.TitleCategoryKey
import app.zapitch.domain.model.TitleKey
import app.zapitch.domain.model.TitleKind
import app.zapitch.domain.port.Clock
import app.zapitch.presentation.app.AppViewModel
import app.zapitch.presentation.backup.BackupContent
import app.zapitch.presentation.backup.RestoreViewModel
import app.zapitch.presentation.browse.ChannelBrowserViewModel
import app.zapitch.presentation.browse.ChannelSearchViewModel
import app.zapitch.presentation.home.HomeViewModel
import app.zapitch.presentation.library.LibraryViewModel
import app.zapitch.presentation.lock.PinPrompt
import app.zapitch.presentation.ondemand.TitleBrowserViewModel
import app.zapitch.presentation.ondemand.TitleSearchViewModel
import app.zapitch.presentation.ondemand.TitleViewModel
import app.zapitch.presentation.ondemand.WatchViewModel
import app.zapitch.presentation.player.PlayerViewModel
import app.zapitch.presentation.profile.RemovedProfilesViewModel
import app.zapitch.presentation.settings.SettingsViewModel
import app.zapitch.presentation.signin.SignInViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The composition root of the Apple apps: what only they have, on top of the [Core] every platform shares. The only
 * place that names their implementations.
 */
public class AppleContainer {
    private val io = Dispatchers.IO
    private val folder = applicationSupport(FOLDER)
    private val logins = KeychainText(KeychainAccountVault.SERVICE)
    private val guides = KeychainText(KeychainGuideAddresses.SERVICE)
    private val devices = KeychainText(KeychainSecret.DEVICES_SERVICE)
    private val backupCodes = KeychainText(KeychainSecret.BACKUPS_SERVICE)
    private val keptStreams = KeptStreams.ofThisApp()

    /** Taken before anything can ask for a login. */
    private val handover =
        KeychainHandover(listOf(logins, guides, devices, backupCodes), "$folder/handover.json").also { it.take() }

    public val core: Core =
        Core(
            Platform(
                database = appleDatabase(folder),
                http = httpClient(),
                vault = KeychainAccountVault(logins, io),
                guideAddresses = KeychainGuideAddresses(guides, io),
                pairedDevices = KeychainSecret(devices, KeychainSecret.DEVICES, io),
                playbackSettings = StoredPlaybackSettings(UserDefaultsFile()),
                pinHasher = CommonCryptoPinHasher(),
                io = io,
                clock =
                    Clock {
                        kotlin.time.Clock.System
                            .now()
                            .toEpochMilliseconds()
                    },
            ),
        )

    public val backups: AppleBackups =
        AppleBackups(KeychainSecret(backupCodes, KeychainSecret.BACKUP_CODE, io), core::gatherBackup)

    public val sync: AppleSync = AppleSync(core.pairedDevices, core.syncTalk)

    /** Lets the version about to replace this one read the logins, and the keys of paired devices. Call it last, just before quitting. */
    public fun handOver(): Unit = handover.leave()

    init {
        core.scope.launch(io) { keptStreams.clearLeftovers() }
        core.scope.launch { core.forgetRemovedProfiles() }
    }

    /** Where the next live channel is kept, so it can be paused and gone back in. */
    public fun keepStream(): KeptStream = keptStreams.next()

    public fun app(): Screen<AppViewModel> = screen { AppViewModel(core.profiles, core.activeProfile) }

    /** Profiles removed on this Mac's other devices, or here. */
    public fun removedProfiles(): Screen<RemovedProfilesViewModel> =
        screen { RemovedProfilesViewModel(core.removedProfiles, core.clock) }

    /** Asks for [profile]'s PIN. */
    public fun unlock(profile: Profile): Unlocking =
        Unlocking(profile, MainScope()) { PinPrompt(profile, core.checkPin, core.recoverPin, core.clock, it) }

    /** Adds the first source, and with it a first profile called [firstProfileName]. */
    public fun signIn(firstProfileName: String): Screen<SignInViewModel> =
        screen { SignInViewModel(core.addSource, profile = null, firstProfileName = firstProfileName) }

    /** Gives [onGathered] what a backup of this device holds, for `BackupFile.swift` to encrypt, or null if it can't. */
    public fun gatherBackup(onGathered: (BackupContent?) -> Unit) {
        MainScope().launch {
            onGathered(
                try {
                    core.gatherBackup()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                },
            )
        }
    }

    /** Puts back profiles from a backup, [watching] as one, or as nobody yet. Reading it would hold up the window. */
    public fun restore(watching: Profile?): Screen<RestoreViewModel> =
        screen {
            RestoreViewModel(
                core.restoreProfiles,
                watching?.id,
            ) { withContext(Dispatchers.Default) { CopyText.copy(it) } }
        }

    /** Without sports and reminders, which have no screen here yet. [refreshIfDue] keeps the channels up to date. */
    public fun home(profile: Profile): Screen<HomeViewModel> {
        val services = core.servicesFor(profile.id)
        return screen {
            HomeViewModel(
                services.observeStations,
                services.library,
                fixtures = flowOf(emptyList()),
                services.follows,
                core.fixtureBoard,
                core.clock,
                services.toggleFavorite,
                services.watch,
                refreshChannels = {},
                services.guideNow,
                services.reminders,
                services.titles,
                core.titleDetails,
                services.suggest,
            )
        }
    }

    public fun liveTv(profile: Profile): Screen<ChannelBrowserViewModel> {
        val services = core.servicesFor(profile.id)
        return screen {
            ChannelBrowserViewModel(
                Section.LiveTv,
                services.catalog,
                services.observeStations,
                services.library,
                services.toggleFavorite,
                services.guideNow,
            )
        }
    }

    public fun channelSearch(profile: Profile): Screen<ChannelSearchViewModel> {
        val services = core.servicesFor(profile.id)
        return screen {
            ChannelSearchViewModel(
                services.observeStations,
                services.library,
                services.toggleFavorite,
                services.guideNow,
            )
        }
    }

    /** Brings [profile]'s channels and guide up to date where they're old. For when nothing plays. */
    public fun refreshIfDue(profile: Profile) {
        core.channelDownloads.startIfDue(profile.sources)
        core.guideDownloads.startIfDue(profile.sources)
    }

    /** Loads what another device brings, until it's cancelled. For while nothing plays. */
    public suspend fun loadArrivals(profile: Profile): Unit = core.loadArrivals(profile.sources)

    /** Because the person asked. */
    public fun refresh(profile: Profile) {
        core.channelDownloads.start(profile.sources)
        core.guideDownloads.start(profile.sources)
    }

    public fun settings(): Screen<SettingsViewModel> = screen { SettingsViewModel(core.playbackSettings) }

    /** Live TV from [channel], zapping through the channels of [query]. */
    public fun player(
        profile: Profile,
        query: ChannelQuery,
        channel: ChannelKey,
    ): Screen<PlayerViewModel> {
        val services = core.servicesFor(profile.id)
        return screen {
            PlayerViewModel(
                query,
                channel,
                services.observeStations,
                services.library,
                core.vault,
                core.streamLocator,
                core.playbackSettings,
                services.lastPlayed,
                core.clock,
                services.toggleFavorite,
                services.guideNow,
            )
        }
    }

    /** Plays in [player] what [model] asks for, from the main thread, until [LivePlayback.close]. */
    public fun livePlayback(
        model: PlayerViewModel,
        player: LiveStreamPlayer,
    ): LivePlayback =
        LivePlayback(
            player,
            model.state.map { it.stream }.distinctUntilChanged(),
            core.playbackSettings.settings
                .map { it.livePause }
                .distinctUntilChanged(),
            requestStream = model::reload,
            onFailed = model::onFailed,
            scope = MainScope(),
        )

    public fun titles(
        profile: Profile,
        kind: TitleKind,
    ): Screen<TitleBrowserViewModel> {
        val services = core.servicesFor(profile.id)
        return screen { TitleBrowserViewModel(kind, profile.sources, services.titles, core.loadTitles) }
    }

    public fun library(profile: Profile): Screen<LibraryViewModel> {
        val services = core.servicesFor(profile.id)
        return screen {
            LibraryViewModel(
                services.observeStations,
                services.library,
                services.watch,
                services.toggleFavorite,
                services.guideNow,
            )
        }
    }

    /** In [category], or in everything of its kind. */
    public fun titleSearch(
        profile: Profile,
        category: TitleCategoryKey,
    ): Screen<TitleSearchViewModel> {
        val services = core.servicesFor(profile.id)
        return screen {
            TitleSearchViewModel(
                category.kind,
                category,
                profile.sources,
                services.titles,
                services.findByTopic,
                core.titleDownloads,
            )
        }
    }

    public fun title(
        profile: Profile,
        key: TitleKey,
    ): Screen<TitleViewModel> {
        val services = core.servicesFor(profile.id)
        return screen {
            TitleViewModel(
                key,
                services.titles,
                core.titleDetails,
                services.findSimilar,
                services.watch,
                core.clock,
            )
        }
    }

    /** A film or an episode, from where it was left unless [fromBeginning]. */
    public fun watch(
        profile: Profile,
        playable: PlayableKey,
        fromBeginning: Boolean,
    ): Screen<WatchViewModel> {
        val services = core.servicesFor(profile.id)
        return screen {
            WatchViewModel(
                playable,
                fromBeginning,
                services.titles,
                core.titleDetails,
                services.watch,
                core.vault,
                core.onDemand,
                core.clock,
                core.playbackSettings,
                core.scope,
            )
        }
    }

    /** Plays in [player] what [model] asks for, from the main thread, until [TitlePlayback.close]. */
    public fun titlePlayback(
        model: WatchViewModel,
        player: TitlePlayer,
    ): TitlePlayback =
        TitlePlayback(
            player,
            model.state,
            object : TitleWatch {
                override fun reload() = model.reload()

                override fun onProgress(
                    positionMillis: Long,
                    durationMillis: Long,
                ) = model.onProgress(positionMillis, durationMillis)

                override fun onEnded() = model.onEnded()

                override fun next() {
                    model.next()
                }

                override fun play(episode: Episode) = model.play(episode)
            },
            scope = MainScope(),
        )

    private fun httpClient() =
        HttpClient(Darwin) {
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_MILLIS
                socketTimeoutMillis = READ_MILLIS
            }
        }

    private companion object {
        /** In Application Support, named as the app is. */
        const val FOLDER = "Zapitch"

        // As on Android: a provider that doesn't answer is down, but a large list may take a while to arrive.
        const val CONNECT_MILLIS = 8_000L
        const val READ_MILLIS = 60_000L
    }
}
