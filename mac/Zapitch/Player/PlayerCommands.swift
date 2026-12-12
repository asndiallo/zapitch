import SwiftUI
import ZapitchCore

/// What the player's menu acts on, while a player is open.
struct PlayerActions {
    let previous: () -> Void
    let next: () -> Void
    let last: (() -> Void)?
    let leave: () -> Void
    /// Whether the player's window stays above other apps' windows.
    let floatsOnTop: Binding<Bool>
    let picture: Binding<PictureFit>
}

extension FocusedValues {
    @Entry var player: PlayerActions?
}

/// The Channel menu, whose shortcuts are the player's keys. They do nothing while no player is open.
struct PlayerCommands: Commands {
    @FocusedValue(\.player) private var player

    var body: some Commands {
        CommandMenu("Channel") {
            Button("Previous Channel") { player?.previous() }
                .keyboardShortcut(.upArrow, modifiers: [])
                .disabled(player == nil)
            Button("Next Channel") { player?.next() }
                .keyboardShortcut(.downArrow, modifiers: [])
                .disabled(player == nil)
            Button("Last Channel Watched") { player?.last?() }
                .keyboardShortcut(.delete, modifiers: [])
                .disabled(player?.last == nil)
            Divider()
            PicturePicker(picture: player?.picture ?? .constant(.whole))
                .disabled(player == nil)
            Toggle("Float on Top", isOn: player?.floatsOnTop ?? .constant(false))
                .disabled(player == nil)
            Divider()
            Button("Back to Live TV") { player?.leave() }
                .keyboardShortcut("[", modifiers: .command)
                .disabled(player == nil)
        }
    }
}
