import Network
import SwiftUI

/// The TVs on this network that announce one thing.
@MainActor
final class TvBrowser: ObservableObject {
    /// As in the TV's LanService.kt, and in project.yml.
    enum Service: String {
        /// Waiting to be paired.
        case pair = "_zapitch-pair._tcp"
        /// Ready to sync with the devices they're paired with.
        case sync = "_zapitch-sync._tcp"
    }

    struct Tv: Identifiable, Equatable {
        let name: String
        let address: String
        /// What it's called by those paired with it.
        let device: String?
        var id: String { address }
    }

    @Published private(set) var found: [Tv] = []
    /// Until the person lets Zapitch find devices.
    @Published private(set) var isBlocked = false
    /// When there's one more, or one has another address.
    var onFound: (() -> Void)?
    private let service: Service
    private var browser: NWBrowser?
    private var retry: Task<Void, Never>?
    private static let retriesAfter = Duration.seconds(5)

    init(_ service: Service) {
        self.service = service
    }

    func start() {
        guard browser == nil else { return }
        let browser = NWBrowser(for: .bonjourWithTXTRecord(type: service.rawValue, domain: nil), using: .tcp)
        browser.browseResultsChangedHandler = { [weak self] results, _ in
            let tvs = results.compactMap { result -> Tv? in
                // Both as in the TV's NsdAdvertiser.kt.
                guard case .service(let name, _, _, _) = result.endpoint,
                    case .bonjour(let record) = result.metadata, let address = record["address"]
                else { return nil }
                return Tv(name: name, address: address, device: record["device"])
            }
            // A TV on two networks is found twice.
            let unique = Dictionary(tvs.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
            let sorted = unique.values.sorted { $0.name < $1.name }
            MainActor.assumeIsolated { self?.use(sorted) }
        }
        browser.stateUpdateHandler = { [weak self] state in
            MainActor.assumeIsolated { self?.follow(state) }
        }
        browser.start(queue: .main)
        self.browser = browser
    }

    private func follow(_ state: NWBrowser.State) {
        isBlocked = if case .waiting = state { true } else { false }
        // It never recovers by itself, and this one may look for as long as Zapitch is open.
        guard case .failed = state, browser != nil else { return }
        stop()
        retry = Task { [weak self] in
            try? await Task.sleep(for: Self.retriesAfter)
            if !Task.isCancelled { self?.start() }
        }
    }

    func stop() {
        retry?.cancel()
        retry = nil
        browser?.cancel()
        browser = nil
        found = []
    }

    private func use(_ tvs: [Tv]) {
        let isMore = tvs.contains { !found.contains($0) }
        found = tvs
        if isMore { onFound?() }
    }
}
