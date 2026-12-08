import Foundation
import ZapitchCore

/// What a player screen holds while it's open: the shared view model, mpv, and what plays one in the other. Closing it
/// frees the provider connection.
@MainActor
final class LivePlayerSession: ObservableObject {
    let screen: Screen<PlayerViewModel>
    let player = MpvPlayer()
    let playback: LivePlayback
    @Published private(set) var tracks = Tracks()
    @Published private(set) var showsPicture = false
    private var awake: NSObjectProtocol?

    var model: PlayerViewModel { screen.model }

    init(container: AppleContainer, profile: Profile, query: ChannelQuery, channel: ChannelKey) {
        screen = container.player(profile: profile, query: query, channel: channel)
        playback = container.livePlayback(model: screen.model, player: player)
        player.playback = playback
        player.onTracks = { [weak self] in
            guard let self else { return }
            tracks = player.tracks
        }
        player.$showsPicture.assign(to: &$showsPicture)
        // Nobody touches the Mac while watching, so the display mustn't sleep.
        awake = ProcessInfo.processInfo.beginActivity(
            options: [.idleDisplaySleepDisabled, .userInitiated], reason: "Playing live TV")
    }

    isolated deinit {
        if let awake { ProcessInfo.processInfo.endActivity(awake) }
        playback.close()
        player.destroy()
        screen.close()
    }
}
