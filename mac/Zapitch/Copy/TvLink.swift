import CryptoKit
import Foundation

/// An encrypted link with a TV on the same network, once the person has seen the same digits on both. Must match the
/// TV's side, `CodeExchange.kt`, which explains it.
struct TvLink: Sendable {
    typealias Failure = TvRequest.Failure

    /// What the link is for. The TV waits for one or the other.
    enum Use: String {
        case copy, pair

        fileprivate var context: String { "zapitch-\(rawValue)-1" }
    }

    /// This Mac or the TV, as they tell each other when they're paired.
    struct Who: Codable { let id, name: String }

    /// To compare with the TV's.
    let code: String
    private let use: Use
    private let tv: TvRequest
    private let shared: SharedSecret
    private let transcript: Data

    /// Thousands of favorites take far less.
    private static let maxBytes = 8 << 20
    /// As long as the TV waits for the person.
    private static let patience: TimeInterval = 300

    private struct Commitment: Encodable { let commitment: Data }
    /// As `KeyDto` in `CodeRoutes.kt`.
    struct Key: Codable { let key, nonce: Data }

    /// Agrees on keys with the TV at `address`, such as "192.168.1.20:40123".
    static func open(_ address: String, for use: Use) async throws(Failure) -> TvLink {
        let tv = try TvRequest(address, maxBytes: maxBytes)
        let mine = P256.KeyAgreement.PrivateKey()
        let myKey = mine.publicKey.x963Representation
        let myNonce = SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) }
        // Committed to before the TV's key is known, so nobody in between can look for one that gives the same digits.
        let commitment = Commitment(commitment: Data(SHA256.hash(data: myKey + myNonce)))
        let answer = try await tv.post("\(use.rawValue)/hello", commitment)
        guard let theirs = try? JSONDecoder().decode(Key.self, from: answer), theirs.nonce.count == 32,
            let theirKey = try? P256.KeyAgreement.PublicKey(x963Representation: theirs.key),
            let shared = try? mine.sharedSecretFromKeyAgreement(with: theirKey)
        else { throw .refused }
        _ = try await tv.post("\(use.rawValue)/reveal", Key(key: myKey, nonce: myNonce))
        let transcript = Data(SHA256.hash(data: myKey + theirs.key + myNonce + theirs.nonce))
        let number = SHA256.hash(data: Data("\(use.context) code".utf8) + transcript).prefix(4)
            .reduce(UInt32(0)) { $0 << 8 | UInt32($1) }
        return TvLink(
            code: String(format: "%06u", number % 1_000_000), use: use, tv: tv, shared: shared, transcript: transcript)
    }

    /// What the TV sends, once the person has agreed there.
    func receive() async throws(Failure) -> String {
        let sealed = try await ask("copy/text")
        guard let box = try? AES.GCM.SealedBox(combined: sealed),
            let text = try? AES.GCM.open(box, using: key("key"), authenticating: Data(use.context.utf8))
        else { throw .refused }
        return String(decoding: text, as: UTF8.self)
    }

    /// Who the TV is, once the person has agreed there, and the key that it and `me` use from then on.
    func pair(as me: Who) async throws(Failure) -> (tv: Who, key: Data) {
        guard let message = try? JSONEncoder().encode(me),
            let sealed = try? AES.GCM.seal(
                message, using: key("key"), authenticating: Data("\(use.context) guest".utf8)
            ).combined
        else { throw .refused }
        let answer = try await ask("pair/device", body: sealed)
        guard let box = try? AES.GCM.SealedBox(combined: answer),
            let opened = try? AES.GCM.open(
                box, using: key("key"), authenticating: Data("\(use.context) host".utf8)),
            let tv = try? JSONDecoder().decode(Who.self, from: opened)
        else { throw .refused }
        return (tv, key("device").withUnsafeBytes { Data($0) })
    }

    private func ask(_ path: String, body: Data? = nil) async throws(Failure) -> Data {
        // Shows the TV that it's this Mac asking.
        let proof = key("proof").withUnsafeBytes { Data($0) }.base64EncodedString()
        do {
            return try await tv.send(path, body: body, headers: ["Zapitch-Proof": proof], timeout: Self.patience)
        } catch {
            // It was there a moment ago: if it no longer answers, it was stopped.
            throw .refused
        }
    }

    private func key(_ use: String) -> SymmetricKey {
        shared.hkdfDerivedSymmetricKey(
            using: SHA256.self, salt: transcript, sharedInfo: Data("\(self.use.context) \(use)".utf8),
            outputByteCount: 32)
    }
}
