import SwiftUI
import ZapitchCore

/// Live TV from one channel, zapping through the list it was chosen from. The controls show while the mouse moves.
struct PlayerView: View {
    @ObservedObject var live: LiveWatch
    @ObservedObject var session: LivePlayerSession
    /// A search of every channel, over the picture that goes on playing.
    @StateObject private var finder: Held<ChannelSearchViewModel>
    @State private var search = SearchField()
    @State private var searching = false
    @State private var found: String?
    let profile: Profile

    init(container: AppleContainer, profile: Profile, live: LiveWatch, session: LivePlayerSession) {
        self.profile = profile
        self.live = live
        self.session = session
        _finder = StateObject(wrappedValue: Held(container.channelSearch(profile: profile)))
    }

    /// Starts anew each time, as the channel looked for last time has been played.
    private func find() {
        search = SearchField()
        searching = true
    }

    var body: some View {
        let model = session.model
        Observing(model.state, session.playback.status) { (state: PlayerUiState, status: PlaybackStatus) in
            PlayerFrame(
                session: session, origin: live.origin.label, status: status, error: state.error, holdsControls: false,
                covered: $searching,
                retry: model.reload, close: live.leave, gone: {}
            ) { picture in
                HStack(alignment: .bottom, spacing: 16) {
                    About(state: state)
                    Spacer()
                    Buttons(state: state, session: session, picture: picture, find: find)
                }
            } over: {
                if searching {
                    ChannelFinder(
                        model: finder.model, search: $search, found: $found,
                        play: { results, station in
                            searching = false
                            model.choose(station: station, found: results.stations.map(\.station))
                        }, close: { searching = false })
                }
            }
            // Zapping can have led to another source than it started with.
            .onChange(of: state.channel.map { !profile.has(source: $0.key.source) } ?? false) { _, gone in
                if gone { live.stop() }
            }
            .finds(searching ? nil : FindAction(label: "Search Channels", run: find))
            .focusedSceneValue(
                \.keep,
                searching
                    ? nil
                    : KeepAction(
                        label: state.favorite ? "Remove from Favorites" : "Add to Favorites",
                        run: { model.toggleFavorite() })
            )
            .focusedSceneValue(
                \.channel,
                searching
                    ? nil
                    : ChannelActions(
                        previous: model.previous, next: model.next, last: state.last == nil ? nil : model.backToLast)
            )
        }
        .tellsSystem(of: session)
    }
}

extension View {
    /// Keeps what the system shows of [session] up to date.
    func tellsSystem(of session: LivePlayerSession) -> some View {
        background {
            Observing(session.model.state, session.playback.pauseState) {
                (state: PlayerUiState, pause: LivePauseState) in
                let info = NowPlayingInfo(state: state, pause: pause)
                Color.clear.task(id: info) {
                    session.nowPlaying.show(
                        title: info.title, subtitle: info.subtitle, canPause: info.canPause, paused: info.paused)
                }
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

/// Beside the picture, so the channel can still be watched while another is looked for.
private struct ChannelFinder: View {
    let model: ChannelSearchViewModel
    @Binding var search: SearchField
    @Binding var found: String?
    let play: (ChannelSearchUiState, Station) -> Void
    let close: () -> Void
    @FocusState private var typing: Bool

    var body: some View {
        VStack(spacing: 14) {
            HStack {
                TextField("Search channels", text: $search.text)
                    .textFieldStyle(.roundedBorder)
                    .controlSize(.large)
                    .focused($typing)
                    .onSubmit { search.entered += 1 }
                Button {
                    close()
                } label: {
                    Label("Close", systemImage: "xmark")
                }
                .labelStyle(.iconOnly)
                .help("Close (Esc)")
            }
            ChannelSearchView(model: model, search: $search, chosen: $found, play: play)
        }
        .padding(16)
        .frame(width: 460)
        .frame(maxHeight: .infinity)
        .background(.pitch.opacity(0.94))
        .frame(maxWidth: .infinity, alignment: .trailing)
        .task { await takeKeyboard(has: { typing }, ask: { typing = true }) }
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
                Text(state.station?.name ?? "").font(.playing)
                if let quality {
                    Text(quality).font(.small).padding(.horizontal, 6).background(.quaternary, in: .capsule)
                }
            }
            if let now = state.guide.now {
                Text(now.title).font(.lead)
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
    let find: () -> Void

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
            Button(action: find) { Label("Search channels", systemImage: "magnifyingglass") }
                .help("Search channels (⌘F)")
            Button {
                session.model.toggleFavorite()
            } label: {
                Label(
                    state.favorite ? "Remove from favorites" : "Add to favorites",
                    systemImage: state.favorite ? "star.fill" : "star")
            }
            .help(state.favorite ? "Remove from favorites (⌘D)" : "Add to favorites (⌘D)")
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
            MuteButton(player: session.player)
            PictureMenu(picture: $picture)
            TracksMenu(tracks: session.tracks, player: session.player)
        }
    }
}
