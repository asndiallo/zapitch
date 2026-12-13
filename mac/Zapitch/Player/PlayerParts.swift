import SwiftUI
import ZapitchCore

/// Sound and subtitles, when there's a choice.
struct TracksMenu: View {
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

struct MuteButton: View {
    @ObservedObject var player: MpvPlayer

    var body: some View {
        let label: LocalizedStringKey = player.muted ? "Unmute" : "Mute"
        Button {
            player.muted.toggle()
        } label: {
            Label(label, systemImage: player.muted ? "speaker.slash.fill" : "speaker.wave.2.fill")
        }
        .help("\(Text(label)) (M)")
    }
}

/// How the picture fills the window.
struct PictureMenu: View {
    @Binding var picture: PictureFit

    var body: some View {
        Menu {
            PicturePicker(picture: $picture).pickerStyle(.inline)
        } label: {
            Label("Picture", systemImage: "aspectratio")
        }
        .menuIndicator(.hidden)
        .fixedSize()
        .help("Picture")
    }
}

/// Loading, reconnecting, or why it doesn't play.
struct StatusView: View {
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
        case .notFound: "The provider says this isn't available."
        case .serverError: "The provider had a problem with this stream."
        case .interrupted: "The stream stopped responding."
        case .unplayable: "This Mac can't play this stream."
        case .notVideo: "The provider isn't sending video for this right now."
        }
    }
}
