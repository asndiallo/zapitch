import Sparkle
import SwiftUI

/// Updates from the project's GitHub releases, through Sparkle, which checks each with the release's key. Only builds
/// of scripts/build-mac-release.sh are told where releases are, so others never offer to replace themselves. As on
/// Android, it looks once a day, never while something plays.
@MainActor
final class Updates: NSObject, ObservableObject, SPUUpdaterDelegate {
    private var controller: SPUStandardUpdaterController?
    private let beforeReplaced: () -> Void
    private var unpacked = false
    /// Whether it was unpacked in the update cycle that's running, so that its failure is that update's.
    private var unpackedNow = false
    @Published private(set) var canCheck = false

    /// Whether this build looks for updates at all.
    var available: Bool { controller != nil }

    /// Calls [beforeReplaced] as the app quits to be replaced by a newer version.
    init(beforeReplaced: @escaping () -> Void) {
        self.beforeReplaced = beforeReplaced
        super.init()
        guard let feed = Bundle.main.object(forInfoDictionaryKey: "SUFeedURL") as? String, !feed.isEmpty else {
            return
        }
        let controller = SPUStandardUpdaterController(
            startingUpdater: true, updaterDelegate: self, userDriverDelegate: nil)
        controller.updater.publisher(for: \.canCheckForUpdates).assign(to: &$canCheck)
        self.controller = controller
        NotificationCenter.default.addObserver(
            self, selector: #selector(willQuit), name: NSApplication.willTerminateNotification, object: nil)
    }

    /// Sparkle installs an unpacked update whenever the app quits, and doesn't always say so just before.
    @objc private func willQuit() {
        if unpacked { beforeReplaced() }
    }

    nonisolated func updater(_ updater: SPUUpdater, didExtractUpdate item: SUAppcastItem) {
        MainActor.assumeIsolated {
            unpacked = true
            unpackedNow = true
        }
    }

    /// An update put off is still installed when the app quits. A later cycle that fails, as one refused while something
    /// plays, changes nothing about it.
    nonisolated func updater(
        _ updater: SPUUpdater, didFinishUpdateCycleFor updateCheck: SPUUpdateCheck, error: (any Error)?
    ) {
        MainActor.assumeIsolated {
            if unpackedNow && error != nil { unpacked = false }
            unpackedNow = false
        }
    }

    /// Skipped, it isn't installed after all.
    nonisolated func updater(
        _ updater: SPUUpdater, userDidMake choice: SPUUserUpdateChoice, forUpdate updateItem: SUAppcastItem,
        state: SPUUserUpdateState
    ) {
        guard choice == .skip else { return }
        MainActor.assumeIsolated { unpacked = false }
    }

    func check() {
        controller?.checkForUpdates(nil)
    }

    nonisolated func updater(_ updater: SPUUpdater, mayPerform updateCheck: SPUUpdateCheck) throws {
        let watching = MainActor.assumeIsolated { PlayerSession.anyOpen }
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
