import SwiftUI
import ZapitchCore

/// Live TV from one channel, zapping through the list it was chosen from. The controls show while the mouse moves.
struct PlayerView: View {
    @StateObject private var session: LivePlayerSession
    let close: () -> Void
    @State private var controlsShown = true
    @State private var hideControls: Task<Void, Never>?
    @State private var escape: Any?
    @State private var window: NSWindow?
    @State private var floatsOnTop = false
    private static let escapeKey: UInt16 = 53

    init(
        container: AppleContainer, profile: Profile, query: ChannelQuery, channel: ChannelKey,
        close: @escaping () -> Void
    ) {
        _session = StateObject(
            wrappedValue: LivePlayerSession(container: container, profile: profile, query: query, channel: channel))
        self.close = close
    }

    var body: some View {
        Observing(
            session.model.state, session.playback.status, session.playback.pauseState, session.settings.playback
        ) { state, status, pause, settings in
            let picture = Binding(get: { settings.picture }, set: { session.settings.choosePicture(picture: $0) })
            ZStack {
                VideoView(player: session.player, moved: showControls) {
                    window?.toggleFullScreen(nil)
                }
                .opacity(session.showsPicture ? 1 : 0)
                .ignoresSafeArea()
                StatusView(status: status, error: state.error, retry: session.model.reload)
                if controlsShown {
                    controls(state, picture)
                        .transition(.opacity)
                }
            }
            .focusedSceneValue(\.player, actions(state, picture))
            .onChange(of: settings.picture, initial: true) { _, picture in session.player.picture = picture }
            .task(id: NowPlayingInfo(state: state, pause: pause)) {
                let info = NowPlayingInfo(state: state, pause: pause)
                session.nowPlaying.show(
                    title: info.title, subtitle: info.subtitle, canPause: info.canPause, paused: info.paused)
            }
        }
        .background(.black)
        .background(HostWindow { window = $0 })
        .onChange(of: floatsOnTop) { _, floats in
            window?.level = floats ? .floating : .normal
        }
        .onAppear {
            showControls()
            // Esc isn't a shortcut a menu can take, so it's caught here while the player shows.
            escape = NSEvent.addLocalMonitorForEvents(matching: .keyDown) { event in
                guard event.keyCode == Self.escapeKey else { return event }
                leave()
                return nil
            }
        }
        .onDisappear {
            // Left, or its window closed.
            session.end()
            if let escape { NSEvent.removeMonitor(escape) }
            escape = nil
            // Only while watching: Live TV's list is an ordinary window.
            window?.level = .normal
        }
    }

    private func controls(_ state: PlayerUiState, _ picture: Binding<PictureFit>) -> some View {
        VStack {
            HStack {
                Button(action: close) { Label("Live TV", systemImage: "chevron.backward") }
                    .labelStyle(.titleAndIcon)
                    .help("Back to Live TV (Esc or ⌘[)")
                Spacer()
                Button {
                    window?.toggleFullScreen(nil)
                } label: {
                    Label("Full screen", systemImage: "arrow.up.left.and.arrow.down.right")
                }
                .help("Full screen")
            }
            Spacer()
            HStack(alignment: .bottom, spacing: 16) {
                About(state: state)
                Spacer()
                Buttons(state: state, session: session, picture: picture)
            }
        }
        .padding(20)
        .buttonStyle(.bordered)
        // Over a picture of any color, the accent may not show.
        .tint(.white)
        .labelStyle(.iconOnly)
        .controlSize(.large)
        .background {
            LinearGradient(
                colors: [.black.opacity(0.6), .clear, .clear, .black.opacity(0.7)], startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()
            .allowsHitTesting(false)
        }
    }

    private func showControls() {
        withAnimation(.easeOut(duration: 0.15)) { controlsShown = true }
        hideControls?.cancel()
        hideControls = Task {
            try? await Task.sleep(for: .seconds(3))
            guard !Task.isCancelled else { return }
            withAnimation(.easeIn(duration: 0.3)) { controlsShown = false }
            NSCursor.setHiddenUntilMouseMoves(true)
        }
    }

    private func actions(_ state: PlayerUiState, _ picture: Binding<PictureFit>) -> PlayerActions {
        let model = session.model
        return PlayerActions(
            previous: model.previous, next: model.next, last: state.last == nil ? nil : model.backToLast,
            leave: leave, floatsOnTop: $floatsOnTop, picture: picture)
    }

    /// Out of full screen first, as a Mac does.
    private func leave() {
        if let window, window.styleMask.contains(.fullScreen) {
            window.toggleFullScreen(nil)
        } else {
            close()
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
            Menu {
                PicturePicker(picture: $picture).pickerStyle(.inline)
            } label: {
                Label("Picture", systemImage: "aspectratio")
            }
            .menuIndicator(.hidden)
            .fixedSize()
            .help("Picture")
            TracksMenu(tracks: session.tracks, player: session.player)
        }
    }
}

/// Sound and subtitles, when there's a choice.
private struct TracksMenu: View {
    let tracks: Tracks
    let player: MpvPlayer

    var body: some View {
        if tracks.audio.count > 1 || !tracks.subtitles.isEmpty {
            Menu {
                if tracks.audio.count > 1 {
                    Section("Audio") {
                        ForEach(tracks.audio) { track in
                            Toggle(track.name, isOn: chosen(track))
                        }
                    }
                }
                if !tracks.subtitles.isEmpty {
                    Section("Subtitles") {
                        Toggle(
                            "Off",
                            isOn: Binding(
                                get: { !tracks.subtitles.contains(where: \.selected) },
                                set: { if $0 { player.subtitlesOff() } }))
                        ForEach(tracks.subtitles) { track in
                            Toggle(track.name, isOn: chosen(track))
                        }
                    }
                }
            } label: {
                Label("Audio and subtitles", systemImage: "captions.bubble")
            }
            .menuIndicator(.hidden)
            .fixedSize()
            .help("Audio and subtitles")
        }
    }

    private func chosen(_ track: Track) -> Binding<Bool> {
        Binding(get: { track.selected }, set: { if $0 { player.choose(track) } })
    }
}

extension Track {
    /// Its language in the Mac's, with what the stream calls it and how many channels the sound has.
    fileprivate var name: String {
        let languageName = language.flatMap { Locale.current.localizedString(forLanguageCode: $0) }
        var parts = [languageName ?? title ?? String(localized: "Track \(id)")]
        if let title, languageName != nil, title != languageName { parts.append(title) }
        if let channels, kind == .audio {
            parts.append(channels == 6 ? "5.1" : channels == 8 ? "7.1" : channels == 2 ? "Stereo" : "\(channels) ch")
        }
        return parts.joined(separator: " · ")
    }
}

/// Loading, reconnecting, or why it doesn't play.
private struct StatusView: View {
    let status: PlaybackStatus
    let error: UiError?
    let retry: () -> Void

    var body: some View {
        Group {
            if let error {
                failed(Text(error.message))
            } else {
                switch onEnum(of: status) {
                case .loading:
                    ProgressView().controlSize(.large)
                case .playing:
                    EmptyView()
                case .reconnecting(let reconnecting):
                    VStack(spacing: 12) {
                        ProgressView().controlSize(.large)
                        Text("Reconnecting… (\(reconnecting.attempt))")
                    }
                case .failed(let failed):
                    self.failed(Text(failed.failure.message))
                }
            }
        }
        .foregroundStyle(.white)
        .tint(.white)
    }

    private func failed(_ message: Text) -> some View {
        VStack(spacing: 12) {
            message.font(.title3).multilineTextAlignment(.center)
            Button("Try again", action: retry).buttonStyle(.borderedProminent)
        }
        .padding(24)
        .background(.black.opacity(0.6), in: .rect(cornerRadius: 12))
    }
}

extension PlaybackFailure {
    fileprivate var message: LocalizedStringKey {
        switch self {
        case .refused: "The provider refused this stream. Another device may be using your connection."
        case .notFound: "The provider says this channel isn't available."
        case .serverError: "The provider had a problem with this stream."
        case .interrupted: "The stream stopped responding."
        case .unplayable: "This Mac can't play this stream."
        case .notVideo: "The provider isn't sending video for this right now."
        }
    }
}
