import SwiftUI
import ZapitchCore

@main
struct ZapitchApp: App {
    /// One for the app's whole life: it holds the database and the provider connections.
    private let container: AppleContainer
    @StateObject private var updates: Updates
    @StateObject private var syncing: Syncing
    @StateObject private var backups: AutomaticBackups
    @StateObject private var removed: RemovedProfiles

    init() {
        let container = AppleContainer()
        self.container = container
        _syncing = StateObject(wrappedValue: Syncing(container.sync))
        _backups = StateObject(wrappedValue: AutomaticBackups(container.backups))
        _removed = StateObject(wrappedValue: RemovedProfiles(container))
        _updates = StateObject(wrappedValue: Updates(beforeReplaced: container.handOver))
        // Tabs would be windows too.
        NSWindow.allowsAutomaticWindowTabbing = false
    }

    var body: some Scene {
        WindowGroup {
            RootView(container: container, syncing: syncing, backups: backups, removed: removed)
                .frame(minWidth: 720, minHeight: 480)
        }
        .commands {
            ProfileCommands(syncing: syncing, backups: backups, removed: removed)
            BrowseCommands()
            PlayerCommands()
            RefreshCommands()
            UpdateCommands(updates: updates)
        }
    }
}
