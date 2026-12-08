import SwiftUI
import ZapitchCore

@main
struct ZapitchApp: App {
    /// One for the app's whole life: it holds the database and the provider connections.
    private let container = AppleContainer()

    var body: some Scene {
        WindowGroup {
            RootView(container: container)
                .frame(minWidth: 720, minHeight: 480)
        }
        .commands { PlayerCommands() }
    }
}
