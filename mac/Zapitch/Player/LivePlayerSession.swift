import Foundation
import ZapitchCore

/// What a player screen holds while it's open: the shared view model, mpv, and what plays one in the other. Ending it
/// frees the provider connection.
@MainActor
final class LivePlayerSession: ObservableObject {
    let screen: Screen<PlayerViewModel>
    private let settingsScreen: Screen<SettingsViewModel>
    let player = MpvPlayer()
    let playback: LivePlayback
    let nowPlaying: NowPlaying
    @Published private(set) var tracks = Tracks()
    @Published private(set) var showsPicture = false
    private var awake: NSObjectProtocol?
    private var ended = false

    /// Whether a player is open, so updates wait for the end of what plays.
    static var anyOpen: Bool { open > 0 }
    private static var open = 0

    var model: PlayerViewModel { screen.model }
    var settings: SettingsViewModel { settingsScreen.model }

    init(container: AppleContainer, profile: Profile, query: ChannelQuery, channel: ChannelKey) {
        screen = container.player(profile: profile, query: query, channel: channel)
        settingsScreen = container.settings()
        playback = container.livePlayback(model: screen.model, player: player)
        player.playback = playback
        let playback = playback
        nowPlaying = NowPlaying(play: { playback.resume() }, pause: { playback.pause() })
        player.onTracks = { [weak self] in
            guard let self else { return }
            tracks = player.tracks
        }
        player.$showsPicture.assign(to: &$showsPicture)
        Self.open += 1
        // Nobody touches the Mac while watching, so the display mustn't sleep.
        awake = ProcessInfo.processInfo.beginActivity(
            options: [.idleDisplaySleepDisabled, .userInitiated], reason: "Playing live TV")
    }

    /// Lets go of the stream, mpv and the screen's work at once. SwiftUI keeps a closed window's views, and lets go of
    /// others only a moment later, while the provider would still count the connection.
    func end() {
        guard !ended else { return }
        ended = true
        Self.open -= 1
        if let awake { ProcessInfo.processInfo.endActivity(awake) }
        nowPlaying.end()
        playback.close()
        player.destroy()
        screen.close()
        settingsScreen.close()
    }

    isolated deinit { end() }
}
