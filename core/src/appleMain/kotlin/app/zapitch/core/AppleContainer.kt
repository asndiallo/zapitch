package app.zapitch.core

import app.zapitch.core.player.LivePlayback
import app.zapitch.core.player.StreamPlayer
import app.zapitch.domain.model.ChannelKey
import app.zapitch.domain.model.ChannelQuery
import app.zapitch.domain.model.Profile
import app.zapitch.domain.model.Section
import app.zapitch.domain.port.Clock
import app.zapitch.presentation.app.AppViewModel
import app.zapitch.presentation.browse.ChannelBrowserViewModel
import app.zapitch.presentation.copy.UseCopyViewModel
import app.zapitch.presentation.lock.PinPrompt
import app.zapitch.presentation.player.PlayerViewModel
import app.zapitch.presentation.settings.SettingsViewModel
import app.zapitch.presentation.signin.SignInViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The composition root of the Apple apps: what only they have, on top of the [Core] every platform shares. The only
 * place that names their implementations.
 */
public class AppleContainer {
    private val io = Dispatchers.IO
    private val folder = applicationSupport(FOLDER)
    private val logins = KeychainText(KeychainAccountVault.SERVICE)
    private val guides = KeychainText(KeychainGuideAddresses.SERVICE)

    /** Taken before anything can ask for a login. */
    private val handover = KeychainHandover(listOf(logins, guides), "$folder/handover.json").also { it.take() }

    public val core: Core =
        Core(
            Platform(
                database = appleDatabase(folder),
                http = httpClient(),
                vault = KeychainAccountVault(logins, io),
                guideAddresses = KeychainGuideAddresses(guides, io),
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

    /** Lets the version about to replace this one read the logins. Call it last, just before quitting. */
    public fun handOver(): Unit = handover.leave()

    public fun app(): Screen<AppViewModel> = screen { AppViewModel(core.profiles, core.activeProfile) }

    /** Asks for [profile]'s PIN. */
    public fun unlock(profile: Profile): Unlocking =
        Unlocking(profile, MainScope()) { PinPrompt(profile, core.checkPin, core.recoverPin, core.clock, it) }

    /** Adds the first source, and with it a first profile called [firstProfileName]. */
    public fun signIn(firstProfileName: String): Screen<SignInViewModel> =
        screen { SignInViewModel(core.addSource, profile = null, firstProfileName = firstProfileName) }

    /** Takes another device's sources and profiles. */
    public fun useCopy(): Screen<UseCopyViewModel> = screen { UseCopyViewModel(core.useCopy, CopyText::copy) }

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

    /** Brings [profile]'s channels and guide up to date where they're old. For when nothing plays. */
    public fun refreshIfDue(profile: Profile) {
        core.channelDownloads.startIfDue(profile.sources)
        core.guideDownloads.startIfDue(profile.sources)
    }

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
        player: StreamPlayer,
    ): LivePlayback =
        LivePlayback(
            player,
            model.state.map { it.stream }.distinctUntilChanged(),
            requestStream = model::reload,
            onFailed = model::onFailed,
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
