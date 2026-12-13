import CryptoKit
import Foundation

/// One conversation with a TV this Mac is paired with. Must match the TV's side, `SyncSession.kt`, which explains it.
struct SyncLink {
    typealias Failure = TvRequest.Failure

    private let tv: TvRequest
    /// What the TV calls this Mac.
    private let me: String
    private let fromGuest: SymmetricKey
    private let fromHost: SymmetricKey
    private var number = 0

    private static let context = "zapitch-sync-1"
    /// As `MAX_SAID_BYTES` in `SyncRoutes.kt`.
    private static let maxBytes = 32 << 20
    /// The first time, a slow TV has everything to merge.
    private static let patience: TimeInterval = 60

    private struct Open: Encodable {
        let device: String
        let key, nonce, proof: Data
    }

    /// `paired` is the key from when the two were paired. Refused when the TV no longer has it.
    init(_ address: String, me: String, paired: Data) async throws(Failure) {
        let tv = try TvRequest(address, maxBytes: Self.maxBytes)
        let mine = P256.KeyAgreement.PrivateKey()
        let myKey = mine.publicKey.x963Representation
        let myNonce = SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) }
        let proof = Self.derived(paired, salt: Data(SHA256.hash(data: myKey + myNonce)), "proof")
        let open = Open(device: me, key: myKey, nonce: myNonce, proof: proof.withUnsafeBytes { Data($0) })
        let answer = try await tv.post("sync/open", open)
        guard let theirs = try? JSONDecoder().decode(TvLink.Key.self, from: answer), theirs.nonce.count == 32,
            let theirKey = try? P256.KeyAgreement.PublicKey(x963Representation: theirs.key),
            let shared = try? mine.sharedSecretFromKeyAgreement(with: theirKey)
        else { throw .refused }
        // That the TV has the paired key shows in its first answer, which wouldn't open otherwise.
        let secret = shared.withUnsafeBytes { Data($0) } + paired
        let transcript = Data(SHA256.hash(data: myKey + theirs.key + myNonce + theirs.nonce))
        self.tv = tv
        self.me = me
        fromGuest = Self.derived(secret, salt: transcript, "guest")
        fromHost = Self.derived(secret, salt: transcript, "host")
    }

    /// Gives the TV's answer.
    mutating func say(_ text: String) async throws(Failure) -> String {
        let bound = Data("\(Self.context) \(number)".utf8)
        guard let sealed = try? AES.GCM.seal(Data(text.utf8), using: fromGuest, authenticating: bound).combined
        else { throw .refused }
        let answer = try await tv.send(
            "sync/say", body: sealed, headers: ["Zapitch-Device": me], timeout: Self.patience)
        guard let box = try? AES.GCM.SealedBox(combined: answer),
            let opened = try? AES.GCM.open(box, using: fromHost, authenticating: bound)
        else { throw .refused }
        number += 1
        return String(decoding: opened, as: UTF8.self)
    }

    private static func derived(_ secret: Data, salt: Data, _ use: String) -> SymmetricKey {
        HKDF<SHA256>.deriveKey(
            inputKeyMaterial: SymmetricKey(data: secret), salt: salt, info: Data("\(context) \(use)".utf8),
            outputByteCount: 32)
    }
}
