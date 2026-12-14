import SwiftUI
import ZapitchCore

/// Keeps this Mac the same as the TVs it's paired with, while Zapitch is open on both: when a TV is found, soon after
/// something changes here, and now and then for what changed there, as only this Mac can ask.
@MainActor
final class Syncing: ObservableObject {
    struct Status {
        var last: Date?
        var problem: Problem?
        var isRunning = false
    }

    enum Problem {
        /// The TV was told to stop syncing with this Mac.
        case forgotten
        case notUnderstood
        /// It was announced, but Zapitch was closed there or the network is gone.
        case unreachable
        case failed
    }

    @Published private(set) var tvs: [PairedTv] = []
    @Published private(set) var statuses: [String: Status] = [:]
    let browser = TvBrowser(.sync)

    /// It never changes, and any thread may ask it.
    nonisolated(unsafe) private let sync: AppleSync
    private var running: Task<Void, Never>?
    private var isWantedAgain = false
    private var watching: [Task<Void, Never>] = []

    /// A quiet one is a single question and answer, of a few hundred bytes.
    private static let every = Duration.seconds(30)
    /// For the rest of what's being changed, such as a list put in order.
    private static let settles = Duration.seconds(2)
    /// Two devices that meet need four at most. More means that they'd never agree.
    private static let maxRounds = 12

    init(_ sync: AppleSync) {
        self.sync = sync
        watching = [
            Task { [weak self] in
                for await tvs in sync.tvs() { self?.use(tvs) }
            },
            Task { [weak self] in
                var pending: Task<Void, Never>?
                for await _ in sync.changes() {
                    pending?.cancel()
                    pending = Task { [weak self] in
                        try? await Task.sleep(for: Self.settles)
                        if !Task.isCancelled { self?.now() }
                    }
                }
            },
            Task { [weak self] in
                while !Task.isCancelled {
                    try? await Task.sleep(for: Self.every)
                    self?.now()
                }
            },
        ]
        browser.onFound = { [weak self] in self?.now() }
    }

    /// One at a time. Asked for meanwhile, it runs once more, as the one at work may be past what changed.
    func now() {
        guard !tvs.isEmpty else { return }
        guard running == nil else {
            isWantedAgain = true
            return
        }
        running = Task {
            repeat {
                isWantedAgain = false
                for tv in tvs { await talk(to: tv) }
            } while isWantedAgain
            running = nil
        }
    }

    func isFound(_ tv: PairedTv) -> Bool { address(of: tv) != nil }

    /// Pairs with the TV at the other end of `link`, once the person has agreed there.
    func pair(over link: TvLink) async throws {
        let me = TvLink.Who(id: try await sync.me(), name: Host.current().localizedName ?? "Mac")
        let (tv, key) = try await link.pair(as: me)
        try await sync.keep(tv: PairedTv(id: tv.id, name: tv.name, key: key.base64EncodedString()))
        statuses[tv.id] = nil
    }

    func forget(_ tv: PairedTv) async {
        try? await sync.forget(id: tv.id)
        statuses[tv.id] = nil
    }

    private func use(_ tvs: [PairedTv]) {
        self.tvs = tvs
        // Looking for devices makes macOS ask for permission, so not for someone who has none to find.
        if tvs.isEmpty { browser.stop() } else { browser.start() }
        now()
    }

    private func address(of tv: PairedTv) -> String? { browser.found.first { $0.device == tv.id }?.address }

    private func talk(to tv: PairedTv) async {
        guard let address = address(of: tv), let key = Data(base64Encoded: tv.key) else { return }
        var status = statuses[tv.id] ?? Status()
        status.isRunning = true
        statuses[tv.id] = status
        do {
            try await exchange(address, key)
            status = Status(last: .now)
        } catch {
            status.isRunning = false
            status.problem = problem(error)
        }
        // It may have been forgotten meanwhile.
        if tvs.contains(where: { $0.id == tv.id }) { statuses[tv.id] = status }
    }

    private func exchange(_ address: String, _ key: Data) async throws {
        var link = try await SyncLink(address, me: try await sync.me(), paired: key)
        var said = try await sync.start()
        for _ in 0..<Self.maxRounds {
            let answer = try await link.say(said)
            guard let reply = try await sync.reply(said: answer) else { throw SyncLink.Failure.notUnderstood }
            if reply.done { return }
            said = reply.text
        }
        throw SyncLink.Failure.refused
    }

    private func problem(_ error: Error) -> Problem {
        switch error as? SyncLink.Failure {
        case .notPaired: .forgotten
        case .notUnderstood: .notUnderstood
        case .unreachable: .unreachable
        case .refused, .badAddress, nil: .failed
        }
    }
}
