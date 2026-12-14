import Foundation

/// One question to a TV on the same network, straight and keeping nothing. What matters is encrypted by whoever asks.
struct TvRequest: Sendable {
    enum Failure: Error {
        case badAddress, unreachable
        /// The TV stopped, or is already with another device.
        case refused
        /// The TV doesn't know this Mac, or no longer does.
        case notPaired
        /// One of the two has a newer version, which the other doesn't understand.
        case notUnderstood
    }

    private let base: URL
    private let maxBytes: Int

    private static let session: URLSession = {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.connectionProxyDictionary = [:]
        configuration.timeoutIntervalForRequest = 10
        return URLSession(configuration: configuration)
    }()

    /// `address` is as a TV shows it, such as "192.168.1.20:40123".
    init(_ address: String, maxBytes: Int) throws(Failure) {
        guard let base = URL(string: "http://\(address.trimmingCharacters(in: .whitespaces))"),
            base.host() != nil, base.port != nil, base.path().isEmpty
        else { throw .badAddress }
        self.base = base
        self.maxBytes = maxBytes
    }

    func post(_ path: String, _ body: some Encodable) async throws(Failure) -> Data {
        guard let data = try? JSONEncoder().encode(body) else { throw .refused }
        return try await send(path, body: data)
    }

    /// Asks for `path`, or gives it `body`.
    func send(
        _ path: String, body: Data? = nil, headers: [String: String] = [:], timeout: TimeInterval = 10
    ) async throws(Failure) -> Data {
        var request = URLRequest(url: base.appending(path: path))
        request.timeoutInterval = timeout
        request.allHTTPHeaderFields = headers
        if let body {
            request.httpMethod = "POST"
            request.httpBody = body
        }
        guard let (data, response) = try? await Self.session.data(for: request) else { throw .unreachable }
        let status = (response as? HTTPURLResponse)?.statusCode
        if status == 422 { throw .notUnderstood }
        if status == 403 { throw .notPaired }
        guard let status, 200..<300 ~= status, data.count <= maxBytes else { throw .refused }
        return data
    }
}
