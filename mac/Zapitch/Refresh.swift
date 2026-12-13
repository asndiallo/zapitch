import SwiftUI
import ZapitchCore

/// Downloads a profile's channels and guide again because the person asked, so a failure is worth saying. Those the app
/// starts by itself are silent: the next try comes by itself too.
@MainActor
final class Refresher: ObservableObject {
    @Published var failure: UiError?
    private let container: AppleContainer
    private let profile: Profile

    init(container: AppleContainer, profile: Profile) {
        self.container = container
        self.profile = profile
    }

    func refresh() {
        container.refresh(profile: profile)
        Task {
            for await step in container.core.channelDownloads.operation where !(step is OperationRunning) {
                failure = (step as? OperationFailed)?.error
                return
            }
        }
    }
}

struct RefreshButton: View {
    let container: AppleContainer
    @ObservedObject var refresher: Refresher

    var body: some View {
        Observing(container.core.channelDownloads.operation, container.core.guideDownloads.operation) {
            channels, guide in
            button(running: channels is OperationRunning || guide is OperationRunning)
        }
        .alert("Your channels couldn't be refreshed", isPresented: isFailed, presenting: refresher.failure) { _ in
        } message: { failure in
            Text(failure.message)
        }
    }

    private var isFailed: Binding<Bool> {
        Binding {
            refresher.failure != nil
        } set: { shown in
            if !shown { refresher.failure = nil }
        }
    }

    private func button(running: Bool) -> some View {
        let label: LocalizedStringKey = running ? "Refreshing channels and guide…" : "Refresh channels and guide"
        return Button {
            refresher.refresh()
        } label: {
            if running {
                ProgressView().controlSize(.small)
            } else {
                Label(label, systemImage: "arrow.clockwise")
            }
        }
        .help(label)
        .disabled(running)
        .accessibilityLabel(label)
    }
}

extension FocusedValues {
    /// Nil while something plays: a large download could disturb the stream.
    @Entry var refresher: Refresher?
}

struct RefreshCommands: Commands {
    @FocusedValue(\.refresher) private var refresher

    var body: some Commands {
        CommandGroup(before: .toolbar) {
            Button("Refresh Channels and Guide") { refresher?.refresh() }
                .keyboardShortcut("r")
                .disabled(refresher == nil)
            Divider()
        }
    }
}
