import SwiftUI

/// What the File menu can do with the profiles here.
struct ProfileActions {
    let sync: () -> Void
    /// Nil while there's nothing to save.
    let makeBackup: (() -> Void)?
    let restore: () -> Void
}

extension FocusedValues {
    /// Nil while something plays, as these load channels, which could disturb the stream; and while signing in or with a
    /// sheet open.
    @Entry var profileActions: ProfileActions?
}

struct ProfileCommands: Commands {
    @ObservedObject var syncing: Syncing
    @FocusedValue(\.profileActions) private var actions

    var body: some Commands {
        // In place of New Window: there's one window, so one player, as a provider may allow one connection.
        CommandGroup(replacing: .newItem) {
            Button("Sync with Your TV…") { actions?.sync() }
                .disabled(actions == nil)
            // At any time: it's small, and loads no channels while something plays.
            Button("Sync Now", action: syncing.now)
                .disabled(syncing.tvs.isEmpty)
            Divider()
            Button("Make a Backup…") { actions?.makeBackup?() }
                .disabled(actions?.makeBackup == nil)
            Button("Restore a Backup…") { actions?.restore() }
                .disabled(actions == nil)
        }
    }
}
