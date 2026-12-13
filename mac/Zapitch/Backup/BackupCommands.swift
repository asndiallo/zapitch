import SwiftUI

/// What the File menu can do with the profiles here.
struct BackupActions {
    /// Nil while there's nothing to save.
    let make: (() -> Void)?
    let restore: () -> Void
}

extension FocusedValues {
    /// Nil while something plays, as restoring loads channels, which could disturb the stream; and while signing in or
    /// with a sheet open.
    @Entry var backups: BackupActions?
}

struct BackupCommands: Commands {
    @FocusedValue(\.backups) private var backups

    var body: some Commands {
        // In place of New Window: there's one window, so one player, as a provider may allow one connection.
        CommandGroup(replacing: .newItem) {
            Button("Make a Backup…") { backups?.make?() }
                .disabled(backups?.make == nil)
            Button("Restore a Backup…") { backups?.restore() }
                .disabled(backups == nil)
        }
    }
}
