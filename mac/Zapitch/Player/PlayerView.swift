import SwiftUI
import ZapitchCore

/// Live TV from one channel, zapping through the list it was chosen from. The controls show while the mouse moves.
struct PlayerView: View {
    @StateObject private var session: LivePlayerSession
    let close: () -> Void

    init(
        container: AppleContainer, profile: Profile, query: ChannelQuery, channel: ChannelKey,
        close: @escaping () -> Void
    ) {
        _session = StateObject(
            wrappedValue: LivePlayerSession(container: container, profile: profile, query: query, channel: channel))
        self.close = close
    }

    var body: some View {
        let model = session.model
        Observing(model.state, session.playback.status, session.playback.pauseState) {
            (state: PlayerUiState, status: PlaybackStatus, pause: LivePauseState) in
            PlayerFrame(
                session: session, origin: "Live TV", status: status, error: state.error, holdsControls: false,
                retry: model.reload, close: close
            ) { picture in
                HStack(alignment: .bottom, spacing: 16) {
                    About(state: state)
                    Spacer()
                    Buttons(state: state, session: session, picture: picture)
                }
            } over: {
            }
            .focusedSceneValue(
                \.channel,
                ChannelActions(
                    previous: model.previous, next: model.next, last: state.last == nil ? nil : model.backToLast)
            )
            .task(id: NowPlayingInfo(state: state, pause: pause)) {
                let info = NowPlayingInfo(state: state, pause: pause)
                session.nowPlaying.show(
                    title: info.title, subtitle: info.subtitle, canPause: info.canPause, paused: info.paused)
            }
        }
    }
}

/// What the system is shown of the player; a change shows it again.
private struct NowPlayingInfo: Equatable {
    let title: String
    let subtitle: String?
    let canPause: Bool
    let paused: Bool

    init(state: PlayerUiState, pause: LivePauseState) {
        title = state.station?.name ?? ""
        subtitle = state.guide.now?.title
        canPause = pause.available
        paused = pause.paused
    }
}

/// The channel, the quality playing and what's on.
private struct About: View {
    let state: PlayerUiState

    /// Only when the channel comes in more than one.
    private var quality: String? {
        guard let station = state.station, station.variants.count > 1 else { return nil }
        return state.channel?.variant?.label
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline) {
                if let number = state.number {
                    Text(number.intValue, format: .number).monospacedDigit().foregroundStyle(.secondary)
                }
                Text(state.station?.name ?? "").font(.title.bold())
                if let quality {
                    Text(quality).font(.callout).padding(.horizontal, 6).background(.quaternary, in: .capsule)
                }
            }
            if let now = state.guide.now {
                Text(now.title).font(.title3)
            }
            if let next = state.guide.next {
                Text("Next: \(next.title)").foregroundStyle(.secondary)
            }
        }
        .foregroundStyle(.white)
        .shadow(radius: 4)
    }
}

private struct Buttons: View {
    let state: PlayerUiState
    @ObservedObject var session: LivePlayerSession
    @Binding var picture: PictureFit

    var body: some View {
        HStack(spacing: 8) {
            Button(action: session.model.previous) { Label("Previous channel", systemImage: "chevron.up") }
                .help("Previous channel (↑)")
            Button(action: session.model.next) { Label("Next channel", systemImage: "chevron.down") }
                .help("Next channel (↓)")
            if let last = state.last {
                Button(action: session.model.backToLast) {
                    Label("Last channel watched", systemImage: "arrow.uturn.backward")
                }
                .help("Back to \(last.name)")
            }
            Button {
                session.model.toggleFavorite()
            } label: {
                Label(
                    state.favorite ? "Remove from favorites" : "Add to favorites",
                    systemImage: state.favorite ? "star.fill" : "star")
            }
            .help(state.favorite ? "Remove from favorites" : "Add to favorites")
            if let station = state.station, station.variants.count > 1 {
                Menu {
                    ForEach(station.variants, id: \.key) { channel in
                        Toggle(
                            channel.variant?.label ?? channel.name,
                            isOn: Binding(
                                get: { channel.key == state.channel?.key },
                                set: { if $0 { session.model.chooseQuality(choice: channel) } }))
                    }
                } label: {
                    Label("Quality", systemImage: "slider.horizontal.3")
                }
                .menuIndicator(.hidden)
                .fixedSize()
                .help("Quality")
            }
            PictureMenu(picture: $picture)
            TracksMenu(tracks: session.tracks, player: session.player)
        }
    }
}
