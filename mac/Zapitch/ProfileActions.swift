import SwiftUI
import ZapitchCore

/// What the File menu can do with the profiles here.
struct ProfileActions {
    let sync: () -> Void
    /// Nil while there's nothing to save.
    let makeBackup: (() -> Void)?
    let restore: () -> Void
    /// Nil while there's nothing to save.
    let automatic: (() -> Void)?
}

extension FocusedValues {
    /// Nil while something plays, as these load channels, which could disturb the stream; and while signing in or with a
    /// sheet open.
    @Entry var profileActions: ProfileActions?
}

struct ProfileCommands: Commands {
    @ObservedObject var syncing: Syncing
    @ObservedObject var backups: AutomaticBackups
    @ObservedObject var removed: RemovedProfiles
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
            // Said here too: nobody opens a window to see whether something still works by itself.
            Button(backups.problem == nil ? "Automatic Backups…" : "Automatic Backups Aren't Working…") {
                actions?.automatic?()
            }
            .disabled(actions?.automatic == nil)
            Button("Restore a Backup…") { actions?.restore() }
                .disabled(actions == nil)
            if !removed.choices.isEmpty {
                Menu("Bring Back a Profile") {
                    ForEach(removed.choices, id: \.key) { choice in
                        Button("\(choice.name), ^[\(Int(choice.daysLeft)) day](inflect: true) left") {
                            removed.asked.send(choice)
                        }
                    }
                }
            }
        }
    }
}

extension RemovedChoice {
    /// For SwiftUI, which can't compare the shared id Kotlin gives.
    fileprivate var key: String { "\(id)" }
}
