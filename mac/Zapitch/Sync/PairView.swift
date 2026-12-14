import SwiftUI

/// Connects this Mac with a TV: find it, then compare the digits both show.
struct PairView: View {
    let syncing: Syncing
    let paired: () -> Void
    @StateObject private var browser = TvBrowser(.pair)
    @State private var step = Step.looking
    @State private var address = ""
    @State private var problem: LocalizedStringKey?
    /// The step that waits for the TV, stopped when the sheet closes.
    @State private var work: Task<Void, Never>?

    private enum Step {
        case looking, connecting
        case comparing(TvLink)
        case waiting(TvLink)
    }

    var body: some View {
        VStack(spacing: 18) { steps }
            .onAppear { browser.start() }
            .onDisappear {
                browser.stop()
                work?.cancel()
            }
    }

    @ViewBuilder private var steps: some View {
        switch step {
        case .looking: looking
        case .connecting: ProgressView()
        case .comparing(let link):
            digits(link)
            SheetNote("Does your TV show the same number?")
            HStack(spacing: 12) {
                Button("They're Different") { step = .looking }
                Button("They Match") { pair(link) }
                    .buttonStyle(PrimaryButtonStyle())
            }
        case .waiting(let link):
            digits(link)
            SheetNote("Now say on your TV that the numbers match.")
            ProgressView().controlSize(.small)
        }
    }

    @ViewBuilder private var looking: some View {
        SheetNote(
            "On your TV, open Zapitch and choose Sync with your Mac. It's on the first screen of a new TV, and in Settings, Other devices."
        )
        if browser.found.isEmpty {
            ProgressView().controlSize(.small)
        }
        ForEach(browser.found) { tv in
            Button(tv.name) { connect(tv.address) }.buttonStyle(PrimaryButtonStyle())
        }
        HStack {
            TextField("Or type the address your TV shows", text: $address)
                .textFieldStyle(.roundedBorder)
                .frame(width: 260)
                .onSubmit { connect(address) }
            Button("Connect") { connect(address) }.disabled(address.isEmpty)
        }
        if let problem { Text(problem).foregroundStyle(.red) }
    }

    private func digits(_ link: TvLink) -> some View {
        Text("\(String(link.code.prefix(3))) \(String(link.code.suffix(3)))")
            .font(.system(size: 44, weight: .semibold).monospacedDigit())
            .kerning(3)
    }

    private func connect(_ address: String) {
        guard !address.isEmpty else { return }
        problem = nil
        step = .connecting
        run { step = .comparing(try await TvLink.open(address)) }
    }

    private func pair(_ link: TvLink) {
        step = .waiting(link)
        run {
            try await syncing.pair(over: link)
            paired()
        }
    }

    private func run(_ block: @escaping @MainActor () async throws -> Void) {
        work?.cancel()
        work = Task {
            do {
                try await block()
            } catch {
                guard !Task.isCancelled else { return }
                step = .looking
                problem =
                    switch error as? TvLink.Failure {
                    case .badAddress: "That isn't an address like the one on your TV."
                    case .unreachable:
                        "Couldn't reach your TV. Check that both are on the same network, and that Zapitch may find devices in System Settings, Privacy & Security, Local Network."
                    case .refused, .notPaired, .notUnderstood:
                        "Your TV stopped, or is with another device. Start again there."
                    case nil: "This Mac couldn't keep the connection. Please try again."
                    }
            }
        }
    }
}
