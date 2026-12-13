import CryptoKit
import Foundation

/// An encrypted link with a TV on the same network, once the person has seen the same digits on both. Must match the
/// TV's side, `CopyExchange.kt`, which explains it.
struct TvLink: Sendable {
    enum Failure: Error {
        case badAddress, unreachable
        /// The TV stopped, or is already with another device.
        case refused
    }

    /// To compare with the TV's.
    let code: String
    private let base: URL
    private let key: SymmetricKey
    /// Shows the TV that it's this Mac asking.
    private let proof: String

    private static let context = "zapitch-copy-1"
    /// Thousands of favorites take far less.
    private static let maxBytes = 8 << 20

    /// Talks straight to the TV, and keeps nothing.
    private static let session: URLSession = {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.connectionProxyDictionary = [:]
        configuration.timeoutIntervalForRequest = 10
        return URLSession(configuration: configuration)
    }()

    private struct Commitment: Encodable { let commitment: Data }
    private struct Key: Codable { let key, nonce: Data }

    /// Agrees on a key with the TV at `address`, such as "192.168.1.20:40123".
    static func open(_ address: String) async throws(Failure) -> TvLink {
        guard let base = URL(string: "http://\(address.trimmingCharacters(in: .whitespaces))"),
            base.host() != nil, base.port != nil, base.path().isEmpty
        else { throw .badAddress }
        let mine = P256.KeyAgreement.PrivateKey()
        let myKey = mine.publicKey.x963Representation
        let myNonce = SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) }
        // Committed to before the TV's key is known, so nobody in between can look for one that gives the same digits.
        let answer = try await post(base, "hello", Commitment(commitment: Data(SHA256.hash(data: myKey + myNonce))))
        guard let theirs = try? JSONDecoder().decode(Key.self, from: answer), theirs.nonce.count == 32,
            let theirKey = try? P256.KeyAgreement.PublicKey(x963Representation: theirs.key),
            let shared = try? mine.sharedSecretFromKeyAgreement(with: theirKey)
        else { throw .refused }
        _ = try await post(base, "reveal", Key(key: myKey, nonce: myNonce))
        let transcript = Data(SHA256.hash(data: myKey + theirs.key + myNonce + theirs.nonce))
        let number = SHA256.hash(data: Data("\(context) code".utf8) + transcript).prefix(4)
            .reduce(UInt32(0)) { $0 << 8 | UInt32($1) }
        func derived(_ use: String) -> SymmetricKey {
            shared.hkdfDerivedSymmetricKey(
                using: SHA256.self, salt: transcript, sharedInfo: Data("\(context) \(use)".utf8), outputByteCount: 32)
        }
        return TvLink(
            code: String(format: "%06u", number % 1_000_000), base: base, key: derived("key"),
            proof: derived("proof").withUnsafeBytes { Data($0) }.base64EncodedString())
    }

    /// What the TV sends, once the person has agreed there.
    func receive() async throws(Failure) -> String {
        var request = URLRequest(url: base.appending(path: "copy/text"))
        // As long as the TV waits.
        request.timeoutInterval = 300
        request.setValue(proof, forHTTPHeaderField: "Zapitch-Proof")
        // It was there a moment ago: if it no longer answers, it was stopped.
        guard let sealed = try? await Self.send(request), let box = try? AES.GCM.SealedBox(combined: sealed),
            let text = try? AES.GCM.open(box, using: key, authenticating: Data(Self.context.utf8))
        else { throw .refused }
        return String(decoding: text, as: UTF8.self)
    }

    private static func post(_ base: URL, _ path: String, _ body: some Encodable) async throws(Failure) -> Data {
        var request = URLRequest(url: base.appending(path: "copy/\(path)"))
        request.httpMethod = "POST"
        request.httpBody = try? JSONEncoder().encode(body)
        return try await send(request)
    }

    private static func send(_ request: URLRequest) async throws(Failure) -> Data {
        guard let (data, response) = try? await session.data(for: request) else { throw .unreachable }
        guard let status = (response as? HTTPURLResponse)?.statusCode, 200..<300 ~= status, data.count <= maxBytes
        else { throw .refused }
        return data
    }
}
