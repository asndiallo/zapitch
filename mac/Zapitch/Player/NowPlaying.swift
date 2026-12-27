import MediaPlayer
import ZapitchCore

/// What Control Center, the media keys and headphones see of the player, as Android's SystemControls: they play, pause
/// and move only as the screen can, and never choose what plays. It ends with the player.
@MainActor
final class NowPlaying {
    /// Moving through a film, which live TV can't do.
    struct Move {
        let skip: (_ forward: Bool) -> Void
        let seek: (_ positionMillis: Int64) -> Void
    }

    private static let skipped: NSNumber = 10
    private let center = MPRemoteCommandCenter.shared()
    private let moves: Bool
    private var targets: [(MPRemoteCommand, Any)] = []
    private var paused = false

    init(play: @escaping () -> Void, pause: @escaping () -> Void, move: Move? = nil) {
        moves = move != nil
        for command in [
            center.nextTrackCommand, center.previousTrackCommand, center.changePlaybackPositionCommand,
            center.skipForwardCommand, center.skipBackwardCommand, center.seekForwardCommand,
            center.seekBackwardCommand, center.changePlaybackRateCommand, center.changeRepeatModeCommand,
            center.changeShuffleModeCommand,
        ] {
            command.isEnabled = false
        }
        listen(center.playCommand) { _ in play() }
        listen(center.pauseCommand) { _ in pause() }
        listen(center.togglePlayPauseCommand) { [weak self] _ in
            if self?.paused == true { play() } else { pause() }
        }
        guard let move else { return }
        center.skipForwardCommand.preferredIntervals = [Self.skipped]
        center.skipBackwardCommand.preferredIntervals = [Self.skipped]
        listen(center.skipForwardCommand) { _ in move.skip(true) }
        listen(center.skipBackwardCommand) { _ in move.skip(false) }
        listen(center.changePlaybackPositionCommand) { event in
            guard let event = event as? MPChangePlaybackPositionCommandEvent else { return }
            move.seek(Int64(event.positionTime * 1000))
        }
    }

    /// [title] is the channel or the film, [subtitle] what's on it or the episode. [progress] is nil for live TV; the
    /// system moves it along by itself, at [speed].
    func show(
        title: String, subtitle: String?, canPause: Bool, paused: Bool, progress: ZapitchCore.Progress? = nil,
        speed: Float = PlaybackSpeed.shared.NORMAL
    ) {
        self.paused = paused
        center.pauseCommand.isEnabled = canPause && !paused
        center.playCommand.isEnabled = paused
        center.togglePlayPauseCommand.isEnabled = canPause || paused
        if moves {
            let known = progress.map { $0.durationMillis > 0 } ?? false
            for command in [
                center.skipForwardCommand, center.skipBackwardCommand, center.changePlaybackPositionCommand,
            ] {
                command.isEnabled = known
            }
        }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: title,
            MPNowPlayingInfoPropertyIsLiveStream: !moves,
            MPNowPlayingInfoPropertyMediaType: MPNowPlayingInfoMediaType.video.rawValue,
        ]
        if let subtitle { info[MPMediaItemPropertyArtist] = subtitle }
        if let progress, progress.durationMillis > 0 {
            info[MPMediaItemPropertyPlaybackDuration] = Double(progress.durationMillis) / 1000
            info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = Double(progress.positionMillis) / 1000
            info[MPNowPlayingInfoPropertyPlaybackRate] = paused ? 0 : Double(speed)
            info[MPNowPlayingInfoPropertyDefaultPlaybackRate] = Double(speed)
        }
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

    private func listen(_ command: MPRemoteCommand, _ action: @escaping (MPRemoteCommandEvent) -> Void) {
        command.isEnabled = false
        // The system calls these on the main thread.
        let target = command.addTarget { event in
            MainActor.assumeIsolated { action(event) }
            return .success
        }
        targets.append((command, target))
    }
}
