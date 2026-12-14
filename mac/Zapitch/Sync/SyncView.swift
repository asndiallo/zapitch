import SwiftUI
import ZapitchCore

/// The TVs this Mac is kept the same as, and connecting another.
struct SyncView: View {
    @ObservedObject var syncing: Syncing
    @ObservedObject private var browser: TvBrowser
    let close: () -> Void
    @State private var isAdding = false
    /// The TV asked to be forgotten, which takes a second click.
    @State private var leaving: String?

    init(syncing: Syncing, close: @escaping () -> Void) {
        self.syncing = syncing
        self.browser = syncing.browser
        self.close = close
    }

    var body: some View {
        VStack(spacing: 18) {
            Text("Sync with Your TV").font(.title2.weight(.semibold))
            Spacer(minLength: 0)
            if syncing.tvs.isEmpty || isAdding {
                PairView(syncing: syncing) { isAdding = false }
            } else {
                paired
            }
            Spacer(minLength: 0)
            Button(syncing.tvs.isEmpty ? "Cancel" : "Close", action: close).keyboardShortcut(.cancelAction)
        }
        .multilineTextAlignment(.center)
        .padding(24)
    }

    @ViewBuilder private var paired: some View {
        SheetNote(
            "Logins, profiles, favorites and history stay the same while Zapitch is open on both. A profile or source you remove on one goes from the other too."
        )
        ForEach(syncing.tvs, id: \.id) { tv in
            HStack(spacing: 12) {
                Image(systemName: "tv").foregroundStyle(.softChalk)
                VStack(alignment: .leading, spacing: 2) {
                    Text(tv.name).fontWeight(.semibold)
                    // How long ago it was goes on changing while this is open.
                    TimelineView(.periodic(from: .now, by: 10)) { _ in
                        status(of: tv).font(.callout).foregroundStyle(.softChalk)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                Spacer(minLength: 0)
                Button(leaving == tv.id ? "Click Again to Stop" : "Stop Syncing") { forget(tv) }
            }
            .multilineTextAlignment(.leading)
        }
        HStack(spacing: 12) {
            Button("Add a TV") { isAdding = true }
            Button("Sync Now", action: syncing.now).buttonStyle(PrimaryButtonStyle())
                .keyboardShortcut(.defaultAction)
        }
    }

    private func forget(_ tv: PairedTv) {
        guard leaving == tv.id else {
            leaving = tv.id
            return
        }
        leaving = nil
        Task { await syncing.forget(tv) }
    }

    private func status(of tv: PairedTv) -> Text {
        let status = syncing.statuses[tv.id] ?? Syncing.Status()
        if status.isRunning { return Text("Syncing…") }
        switch status.problem {
        case .forgotten: return Text("This TV no longer syncs with this Mac. Stop syncing here, then add it again.")
        case .notUnderstood: return Text("Update Zapitch on both to sync.")
        case .failed: return Text("Couldn't sync. It's tried again soon.")
        case .unreachable, nil: break
        }
        if browser.isBlocked {
            return Text("Let Zapitch find devices in System Settings, Privacy & Security, Local Network.")
        }
        let isReached = syncing.isFound(tv) && status.problem == nil
        guard let last = status.last else {
            return isReached ? Text("Syncing…") : Text("Not found. Open Zapitch on this TV, or add it again.")
        }
        let when = last.formatted(.relative(presentation: .named))
        if isReached { return Text("Synced \(when)") }
        return Text("Synced \(when). Not found now: open Zapitch on this TV, or add it again.")
    }
}
