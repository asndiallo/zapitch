import SwiftUI
import ZapitchCore

/// Copies a TV's logins and profiles to this Mac: find it, compare the digits, then load its channels.
struct CopyFromTvView: View {
    /// Whether there are profiles here to lose.
    let replaces: Bool
    let close: () -> Void
    @StateObject private var copy: Held<UseCopyViewModel>
    @StateObject private var browser = TvBrowser()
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

    init(container: AppleContainer, replaces: Bool, close: @escaping () -> Void) {
        self.replaces = replaces
        self.close = close
        _copy = StateObject(wrappedValue: Held(container.useCopy()))
    }

    var body: some View {
        Observing(copy.model.state) { state in
            VStack(spacing: 18) {
                Text("Set Up from Your TV").font(.title2.weight(.semibold))
                Spacer(minLength: 0)
                switch onEnum(of: state) {
                case .idle: steps
                case .running:
                    ProgressView()
                    Text("Loading your channels…")
                case .done(let done): finished(unloaded: done.unloaded)
                case .unusable:
                    note("This Mac can't use what your TV sent. Update Zapitch on both, then try again.")
                case .failed(let failed):
                    note(failed.error.message)
                    note("Nothing on this Mac was changed.")
                }
                Spacer(minLength: 0)
                // Not while loading: there's nothing left to stop that would leave things clearer.
                if !(state is UseCopyStateRunning) {
                    Button(state is UseCopyStateIdle ? "Cancel" : "Close", action: close)
                        .keyboardShortcut(.cancelAction)
                }
            }
            .multilineTextAlignment(.center)
            .padding(24)
            .interactiveDismissDisabled(state is UseCopyStateRunning)
            .onChange(of: (state as? UseCopyStateDone)?.unloaded.isEmpty) { _, clean in if clean == true { close() } }
        }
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
            note("Does your TV show the same number?")
            if replaces { warning }
            HStack(spacing: 12) {
                Button("They're Different") { step = .looking }
                Button(replaces ? "They Match: Replace" : "They Match") { receive(link) }
                    .buttonStyle(PrimaryButtonStyle())
            }
        case .waiting(let link):
            digits(link)
            note("Now say on your TV that the numbers match.")
            ProgressView().controlSize(.small)
        }
    }

    @ViewBuilder private var looking: some View {
        note("On your TV, open Zapitch, then Settings, Other devices, and choose Set up another device.")
        if replaces { warning }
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

    @ViewBuilder private func finished(unloaded: [String]) -> some View {
        if !unloaded.isEmpty {
            note("Your profiles are here, but these sources' channels couldn't be loaded:")
            Text(unloaded.joined(separator: "\n"))
            note("Set up from your TV again once they work.")
        }
    }

    private var warning: some View {
        Text("This replaces the profiles and favorites on this Mac with your TV's.").fontWeight(.semibold)
    }

    private func note(_ text: LocalizedStringKey) -> some View {
        Text(text).foregroundStyle(.softChalk).fixedSize(horizontal: false, vertical: true)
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
        run { () async throws(TvLink.Failure) in step = .comparing(try await TvLink.open(address)) }
    }

    private func receive(_ link: TvLink) {
        step = .waiting(link)
        run { () async throws(TvLink.Failure) in
            let text = try await link.receive()
            if !Task.isCancelled { copy.model.use(text: text) }
        }
    }

    private func run(_ block: @escaping @MainActor () async throws(TvLink.Failure) -> Void) {
        work?.cancel()
        work = Task {
            do throws(TvLink.Failure) {
                try await block()
            } catch {
                guard !Task.isCancelled else { return }
                step = .looking
                problem =
                    switch error {
                    case .badAddress: "That isn't an address like the one on your TV."
                    case .unreachable:
                        "Couldn't reach your TV. Check that both are on the same network, and that Zapitch may find devices in System Settings, Privacy & Security, Local Network."
                    case .refused: "Your TV stopped, or is with another device. Start again there."
                    }
            }
        }
    }
}
