import Sparkle
import SwiftUI

/// Updates from the project's GitHub releases, through Sparkle, which checks each with the release's key. Only builds
/// of scripts/build-mac-release.sh are told where releases are, so others never offer to replace themselves. As on
/// Android, it looks once a day, never while something plays.
@MainActor
final class Updates: NSObject, ObservableObject, SPUUpdaterDelegate {
    private var controller: SPUStandardUpdaterController?
    @Published private(set) var canCheck = false

    /// Whether this build looks for updates at all.
    var available: Bool { controller != nil }

    override init() {
        super.init()
        guard let feed = Bundle.main.object(forInfoDictionaryKey: "SUFeedURL") as? String, !feed.isEmpty else {
            return
        }
        let controller = SPUStandardUpdaterController(
            startingUpdater: true, updaterDelegate: self, userDriverDelegate: nil)
        controller.updater.publisher(for: \.canCheckForUpdates).assign(to: &$canCheck)
        self.controller = controller
    }

    func check() {
        controller?.checkForUpdates(nil)
    }

    nonisolated func updater(_ updater: SPUUpdater, mayPerform updateCheck: SPUUpdateCheck) throws {
        let watching = MainActor.assumeIsolated { LivePlayerSession.anyOpen }
        if updateCheck == .updatesInBackground && watching {
            throw CocoaError(.userCancelled)
        }
    }
}

/// Zapitch ▸ Check for Updates…, in builds that look for them.
struct UpdateCommands: Commands {
    @ObservedObject var updates: Updates

    var body: some Commands {
        CommandGroup(after: .appInfo) {
            if updates.available {
                Button("Check for Updates…", action: updates.check)
                    .disabled(!updates.canCheck)
            }
        }
    }
}
