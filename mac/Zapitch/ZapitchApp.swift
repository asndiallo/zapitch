import SwiftUI
import ZapitchCore

@main
struct ZapitchApp: App {
    /// One for the app's whole life: it holds the database and the provider connections.
    private let container: AppleContainer
    @StateObject private var updates: Updates

    init() {
        let container = AppleContainer()
        self.container = container
        _updates = StateObject(wrappedValue: Updates(beforeReplaced: container.handOver))
        // Tabs would be windows too.
        NSWindow.allowsAutomaticWindowTabbing = false
    }

    var body: some Scene {
        WindowGroup {
            RootView(container: container)
                .frame(minWidth: 720, minHeight: 480)
        }
        .commands {
            // One window, so one player: a provider may allow one connection.
            CommandGroup(replacing: .newItem) {}
            BrowseCommands()
            PlayerCommands()
            RefreshCommands()
            UpdateCommands(updates: updates)
        }
    }
}
