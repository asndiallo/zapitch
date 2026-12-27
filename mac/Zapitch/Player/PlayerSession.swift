import Foundation
import ZapitchCore

/// What every player screen holds while it's open: mpv, what the system sees of it, and the settings. Ending it frees
/// the provider connection.
@MainActor
class PlayerSession: ObservableObject {
    let player: MpvPlayer
    let nowPlaying: NowPlaying
    private let settingsScreen: Screen<SettingsViewModel>
    private let stop: () -> Void
    private let release: () -> Void
    @Published private(set) var tracks = Tracks()
    @Published private(set) var showsPicture = false
    private var awake: NSObjectProtocol?
    private var ended = false

    /// Whether a player is open, so updates wait for the end of what plays.
    static var anyOpen: Bool { open > 0 }
    private static var open = 0

    var settings: SettingsViewModel { settingsScreen.model }

    /// [stop] lets go of the stream, before mpv goes; [release] of the rest, after.
    init(
        container: AppleContainer, player: MpvPlayer, nowPlaying: NowPlaying, stop: @escaping () -> Void,
        release: @escaping () -> Void
    ) {
        self.player = player
        self.nowPlaying = nowPlaying
        self.stop = stop
        self.release = release
        settingsScreen = container.settings()
        player.onTracks = { [weak self] in
            guard let self else { return }
            // Its own, as the one given to init would be held by this, and so by itself, for good.
            tracks = self.player.tracks
        }
        player.$showsPicture.assign(to: &$showsPicture)
        Self.open += 1
        keepAwake(true)
    }

    /// Nobody touches the Mac while watching, so the display mustn't sleep. It may while a film is paused.
    func keepAwake(_ wanted: Bool) {
        guard !ended, wanted != (awake != nil) else { return }
        if let awake { ProcessInfo.processInfo.endActivity(awake) }
        awake =
            wanted
            ? ProcessInfo.processInfo.beginActivity(
                options: [.idleDisplaySleepDisabled, .userInitiated], reason: "Playing video") : nil
    }

    /// Lets go of the stream, mpv and the screen's work at once. SwiftUI keeps a closed window's views, and lets go of
    /// others only a moment later, while the provider would still count the connection.
    func end() {
        guard !ended else { return }
        keepAwake(false)
        ended = true
        Self.open -= 1
        nowPlaying.end()
        stop()
        player.destroy()
        release()
        settingsScreen.close()
    }

    isolated deinit { end() }
}

/// Live TV, starting with one channel.
@MainActor
final class LivePlayerSession: PlayerSession {
    let model: PlayerViewModel
    let playback: LivePlayback

    init(container: AppleContainer, profile: Profile, query: ChannelQuery, channel: ChannelKey) {
        let player = MpvPlayer(.live(keep: container.keepStream))
        let screen = container.player(profile: profile, query: query, channel: channel)
        let playback = container.livePlayback(model: screen.model, player: player)
        player.playback = playback
        player.recording = playback
        model = screen.model
        self.playback = playback
        super.init(
            container: container, player: player,
            nowPlaying: NowPlaying(play: playback.resume, pause: playback.pause),
            stop: playback.close, release: screen.close)
    }
}

/// A film, or a show from one of its episodes.
@MainActor
final class TitlePlayerSession: PlayerSession {
    let model: WatchViewModel
    let playback: TitlePlayback
    /// Kept from one episode to the next, and forgotten once the player is left.
    @Published var speed = PlaybackSpeed.shared.NORMAL { didSet { player.play(speed: speed) } }

    init(container: AppleContainer, profile: Profile, watching: Watching) {
        let player = MpvPlayer(.titles)
        let screen = container.watch(
            profile: profile, playable: watching.playable, fromBeginning: watching.fromBeginning)
        let playback = container.titlePlayback(model: screen.model, player: player)
        player.playback = playback
        model = screen.model
        self.playback = playback
        super.init(
            container: container, player: player,
            nowPlaying: NowPlaying(
                play: playback.resume, pause: playback.pause,
                move: .init(
                    skip: { playback.skip(forward: $0) }, seek: { playback.seekTo(positionMillis: $0) })),
            stop: playback.close, release: screen.close)
    }
}

/// What to play of a film or a show.
struct Watching {
    let playable: PlayableKey
    let fromBeginning: Bool
}
