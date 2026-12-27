import SwiftUI
import ZapitchCore

/// A film or an episode, from where it was left, and then the next episode.
struct TitlePlayerView: View {
    @StateObject private var session: TitlePlayerSession
    let close: () -> Void
    /// The seek bar is held.
    @State private var seeking = false

    init(container: AppleContainer, profile: Profile, watching: Watching, close: @escaping () -> Void) {
        _session = StateObject(
            wrappedValue: TitlePlayerSession(container: container, profile: profile, watching: watching))
        self.close = close
    }

    var body: some View {
        let playback = session.playback
        Observing(session.model.state, playback.status, playback.paused, playback.upNext) {
            state, status, pausedNow, offer in
            let paused = pausedNow.boolValue
            PlayerFrame(
                session: session, origin: "Back", status: status, error: state.error, holdsControls: paused || seeking,
                covered: .constant(false),
                retry: session.model.reload, close: close, gone: session.end
            ) { picture in
                VStack(alignment: .leading, spacing: 14) {
                    About(state: state)
                    SeekBar(playback: playback, held: $seeking)
                    Buttons(state: state, paused: paused, session: session, picture: picture)
                }
            } over: {
                if let offer {
                    UpNextCard(offer: offer, playback: playback)
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing)
                        // Above the controls, which may show too.
                        .padding(.bottom, 130)
                        .padding(.trailing, 20)
                }
            }
            .focusedSceneValue(
                \.title,
                TitleActions(
                    paused: paused, playOrPause: { paused ? playback.resume() : playback.pause() },
                    skip: { playback.skip(forward: $0) }, next: state.next == nil ? nil : playback.playNext,
                    speed: $session.speed)
            )
            .onChange(of: paused) { session.keepAwake(!paused) }
            .onChange(of: state.finished) { if state.finished { close() } }
            .background {
                SystemDisplay(
                    name: state.name, episode: state.episode?.label, paused: paused, speed: session.speed,
                    session: session)
            }
        }
    }
}

/// Tells the system where the film is. It moves that along by itself, so it's only corrected now and then.
private struct SystemDisplay: View {
    private struct Shown: Equatable {
        let name: String
        let episode: String?
        let paused: Bool
        let speed: Float
        let around: Int64
        let duration: Int64
    }

    private static let correctedEveryMillis: Int64 = 5000
    let name: String
    let episode: String?
    let paused: Bool
    let speed: Float
    let session: TitlePlayerSession

    var body: some View {
        Observing(session.playback.progress) { progress in
            Color.clear.task(
                id: Shown(
                    name: name, episode: episode, paused: paused, speed: speed,
                    around: progress.positionMillis / Self.correctedEveryMillis, duration: progress.durationMillis)
            ) {
                session.nowPlaying.show(
                    title: name, subtitle: episode, canPause: true, paused: paused, progress: progress,
                    speed: speed)
            }
        }
    }
}

private struct About: View {
    let state: WatchUiState

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(state.name).font(.playing)
            if let episode = state.episode { Text(episode.label).font(.lead) }
        }
        .lineLimit(1)
        .foregroundStyle(.white)
        .shadow(radius: 4)
    }
}

/// Where it is, and a way to go anywhere else.
private struct SeekBar: View {
    let playback: TitlePlayback
    @Binding var held: Bool
    /// Where it's being dragged to. Nothing moves until it's let go of: each move may be a new request.
    @State private var dragged: Double?

    var body: some View {
        Observing(playback.progress) { progress in
            let end = Double(max(progress.durationMillis, 1))
            let at = min(dragged ?? Double(progress.positionMillis), end)
            HStack(spacing: 12) {
                Text(clock(Int64(at)))
                Slider(value: Binding(get: { at }, set: { dragged = $0 }), in: 0...end) {
                    Text("Position")
                } onEditingChanged: { dragging in
                    held = dragging
                    guard !dragging, let target = dragged else { return }
                    playback.seekTo(positionMillis: Int64(target))
                    dragged = nil
                }
                .labelsHidden()
                .tint(.lime)
                .controlSize(.small)
                .accessibilityValue(clock(Int64(at)))
                Text(progress.durationMillis > 0 ? clock(progress.durationMillis) : "–:––")
            }
            .font(.small)
            .foregroundStyle(.white)
            .disabled(progress.durationMillis <= 0)
        }
    }
}

private struct Buttons: View {
    let state: WatchUiState
    let paused: Bool
    @ObservedObject var session: TitlePlayerSession
    @Binding var picture: PictureFit

    var body: some View {
        let playback = session.playback
        HStack(spacing: 8) {
            Button {
                playback.skip(forward: false)
            } label: {
                Label("Back 10 seconds", systemImage: "gobackward.10")
            }
            .help("Back 10 seconds (←)")
            Button {
                if paused { playback.resume() } else { playback.pause() }
            } label: {
                Label(paused ? "Play" : "Pause", systemImage: paused ? "play.fill" : "pause.fill").frame(width: 24)
            }
            .help(paused ? "Play (Space)" : "Pause (Space)")
            Button {
                playback.skip(forward: true)
            } label: {
                Label("Forward 10 seconds", systemImage: "goforward.10")
            }
            .help("Forward 10 seconds (→)")
            if let next = state.next {
                Button(action: playback.playNext) { Label("Next episode", systemImage: "forward.end.fill") }
                    .help("Next episode: \(next.label)")
            }
            Spacer()
            if !state.seasons.isEmpty { EpisodesMenu(state: state) { playback.play(episode: $0) } }
            MuteButton(player: session.player)
            SpeedMenu(speed: $session.speed)
            PictureMenu(picture: $picture)
            TracksMenu(tracks: session.tracks, player: session.player)
        }
    }
}

private struct EpisodesMenu: View {
    let state: WatchUiState
    let play: (Episode) -> Void

    var body: some View {
        Menu {
            if state.seasons.count == 1 {
                episodes(of: state.seasons[0])
            } else {
                ForEach(state.seasons, id: \.number) { season in
                    Menu("Season \(season.number)") { episodes(of: season) }
                }
            }
        } label: {
            Label("Episodes", systemImage: "rectangle.stack")
        }
        .menuIndicator(.hidden)
        .fixedSize()
        .help("Episodes")
    }

    private func episodes(of season: Season) -> some View {
        ForEach(season.episodes, id: \.id) { episode in
            Toggle(
                episode.label,
                isOn: Binding(
                    get: { episode.id == state.episode?.id },
                    set: { if $0 { play(episode) } }))
        }
    }
}

private struct UpNextCard: View {
    let offer: UpNextOffer
    let playback: TitlePlayback

    /// Rounded up, so it says 1 for the last second rather than 0.
    private var seconds: Int64? { offer.countdownMillis.map { ($0.int64Value + 999) / 1000 } }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if let seconds { Text("Up next in \(seconds) s") } else { Text("Up next") }
            Text(offer.episode.label).font(.heading).lineLimit(2)
            HStack {
                Button("Play now", action: playback.playNext).buttonStyle(PrimaryButtonStyle())
                Button("Keep watching", action: playback.dismissUpNext).buttonStyle(.bordered).tint(.white)
            }
        }
        .foregroundStyle(.white)
        .padding(18)
        .frame(width: 320, alignment: .leading)
        .background(.sideline.opacity(0.95), in: .rect(cornerRadius: 12))
    }
}
