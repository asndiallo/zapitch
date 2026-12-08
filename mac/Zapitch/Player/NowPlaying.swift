import MediaPlayer

/// What Control Center, the media keys and headphones see of the player, as Android's SystemControls: they play and
/// pause only as the screen can, and never choose what plays or move through live TV. It ends with the player.
@MainActor
final class NowPlaying {
    private let center = MPRemoteCommandCenter.shared()
    private var targets: [(MPRemoteCommand, Any)] = []

    init(play: @escaping () -> Void, pause: @escaping () -> Void) {
        listen(center.playCommand, play)
        listen(center.pauseCommand, pause)
        listen(center.togglePlayPauseCommand) { [weak self] in
            if self?.paused == true { play() } else { pause() }
        }
        for command in [
            center.nextTrackCommand, center.previousTrackCommand, center.changePlaybackPositionCommand,
            center.skipForwardCommand, center.skipBackwardCommand, center.seekForwardCommand,
            center.seekBackwardCommand, center.changePlaybackRateCommand, center.changeRepeatModeCommand,
            center.changeShuffleModeCommand,
        ] {
            command.isEnabled = false
        }
    }

    private var paused = false

    /// [title] is the channel, [subtitle] what's on it.
    func show(title: String, subtitle: String?, canPause: Bool, paused: Bool) {
        self.paused = paused
        center.pauseCommand.isEnabled = canPause && !paused
        center.playCommand.isEnabled = paused
        center.togglePlayPauseCommand.isEnabled = canPause || paused
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: title,
            MPNowPlayingInfoPropertyIsLiveStream: true,
            MPNowPlayingInfoPropertyMediaType: MPNowPlayingInfoMediaType.video.rawValue,
        ]
        if let subtitle { info[MPMediaItemPropertyArtist] = subtitle }
        let infoCenter = MPNowPlayingInfoCenter.default()
        infoCenter.nowPlayingInfo = info
        infoCenter.playbackState = paused ? .paused : .playing
    }

    /// Nothing plays any more: the system forgets the player.
    func end() {
        for (command, target) in targets { command.removeTarget(target) }
        targets = []
        let infoCenter = MPNowPlayingInfoCenter.default()
        infoCenter.nowPlayingInfo = nil
        infoCenter.playbackState = .stopped
    }

    private func listen(_ command: MPRemoteCommand, _ action: @escaping () -> Void) {
        command.isEnabled = false
        // The system calls these on the main thread.
        let target = command.addTarget { _ in
            MainActor.assumeIsolated { action() }
            return .success
        }
        targets.append((command, target))
    }
}
