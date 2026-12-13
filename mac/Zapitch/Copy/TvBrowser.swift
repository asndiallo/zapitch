import Network
import SwiftUI

/// The TVs on this network that are waiting to be copied from.
@MainActor
final class TvBrowser: ObservableObject {
    struct Tv: Identifiable, Equatable {
        let name: String
        let address: String
        var id: String { address }
    }

    @Published private(set) var found: [Tv] = []
    private var browser: NWBrowser?

    func start() {
        guard browser == nil else { return }
        // Both as in the TV's NsdAdvertiser.kt.
        let browser = NWBrowser(for: .bonjourWithTXTRecord(type: "_zapitch._tcp", domain: nil), using: .tcp)
        browser.browseResultsChangedHandler = { [weak self] results, _ in
            let tvs = results.compactMap { result -> Tv? in
                guard case .service(let name, _, _, _) = result.endpoint,
                    case .bonjour(let record) = result.metadata, let address = record["address"]
                else { return nil }
                return Tv(name: name, address: address)
            }
            // A TV on two networks is found twice.
            let unique = Dictionary(tvs.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
            let sorted = unique.values.sorted { $0.name < $1.name }
            MainActor.assumeIsolated { self?.found = sorted }
        }
        browser.start(queue: .main)
        self.browser = browser
    }

    func stop() {
        browser?.cancel()
        browser = nil
        found = []
    }
}
