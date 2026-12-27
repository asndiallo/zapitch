import SwiftUI
import ZapitchCore

/// What the menus act on while any player is open.
struct PlayerActions {
    let leave: () -> Void
    /// Whether the player's window stays above other apps' windows.
    let floatsOnTop: Binding<Bool>
    let picture: Binding<PictureFit>
    let muted: Binding<Bool>
    let fullScreen: () -> Void
}

/// While live TV plays.
struct ChannelActions {
    let previous: () -> Void
    let next: () -> Void
    let last: (() -> Void)?
}

/// While a film or an episode plays.
struct TitleActions {
    let paused: Bool
    let playOrPause: () -> Void
    let skip: (_ forward: Bool) -> Void
    let next: (() -> Void)?
    let speed: Binding<Float>
}

/// While a channel plays beside the lists.
struct CornerActions {
    let grow: () -> Void
    let stop: () -> Void
}

extension FocusedValues {
    @Entry var corner: CornerActions?
    /// How long a channel plays on beside the lists.
    @Entry var whileBrowsing: Binding<WhileBrowsing>?
    @Entry var player: PlayerActions?
    @Entry var channel: ChannelActions?
    @Entry var title: TitleActions?
}

/// The Playback menu, whose shortcuts are the player's keys. They do nothing while nothing plays that they're for.
struct PlayerCommands: Commands {
    @FocusedValue(\.player) private var player
    @FocusedValue(\.channel) private var channel
    @FocusedValue(\.title) private var title
    @FocusedValue(\.corner) private var corner
    @FocusedValue(\.whileBrowsing) private var whileBrowsing

    var body: some Commands {
        CommandMenu("Playback") {
            Button(title?.paused == true ? "Play" : "Pause") { title?.playOrPause() }
                .keyboardShortcut(.space, modifiers: [])
                .disabled(title == nil)
            Button("Back 10 Seconds") { title?.skip(false) }
                .keyboardShortcut(.leftArrow, modifiers: [])
                .disabled(title == nil)
            Button("Forward 10 Seconds") { title?.skip(true) }
                .keyboardShortcut(.rightArrow, modifiers: [])
                .disabled(title == nil)
            Button("Next Episode") { title?.next?() }
                .keyboardShortcut(.rightArrow, modifiers: .command)
                .disabled(title?.next == nil)
            SpeedPicker(speed: title?.speed ?? .constant(PlaybackSpeed.shared.NORMAL))
                .disabled(title == nil)
            Divider()
            Button("Previous Channel") { channel?.previous() }
                .keyboardShortcut(.upArrow, modifiers: [])
                .disabled(channel == nil)
            Button("Next Channel") { channel?.next() }
                .keyboardShortcut(.downArrow, modifiers: [])
                .disabled(channel == nil)
            Button("Last Channel Watched") { channel?.last?() }
                .keyboardShortcut(.delete, modifiers: [])
                .disabled(channel?.last == nil)
            Divider()
            Toggle("Mute", isOn: player?.muted ?? .constant(false))
                .keyboardShortcut("m", modifiers: [])
                .disabled(player == nil)
            Button("Full Screen") { player?.fullScreen() }
                .keyboardShortcut("f", modifiers: [])
                .disabled(player == nil)
            PicturePicker(picture: player?.picture ?? .constant(.whole))
                .disabled(player == nil)
            Toggle("Float on Top", isOn: player?.floatsOnTop ?? .constant(false))
                .disabled(player == nil)
            Divider()
            Button("Leave the Player") { player?.leave() }
                .keyboardShortcut("[", modifiers: .command)
                .disabled(player == nil)
            Button("Back to Full Size") { corner?.grow() }
                .keyboardShortcut("]", modifiers: .command)
                .disabled(corner == nil)
            Button("Stop") { corner?.stop() }
                .keyboardShortcut(".", modifiers: .command)
                .disabled(corner == nil)
            Picker("Keep Playing While Browsing", selection: whileBrowsing ?? .constant(.fiveMinutes)) {
                ForEach(WhileBrowsing.allCases, id: \.self) { kept in
                    if kept == .off { Text("Off").tag(kept) } else { Text("\(kept.minutes) minutes").tag(kept) }
                }
            }
            .disabled(whileBrowsing == nil)
        }
    }
}
