import CryptoKit
import Foundation

/// A backup as a file. Must match the TV's side, `BackupFile.kt`, which explains the format: a file made on either
/// opens on the other, which `scripts/check-backup-format.sh` tries.
enum BackupFile {
    enum Failure: Error {
        /// Or the file is damaged, which can't be told apart.
        case wrongCode
        /// Not a backup, or one from a newer version.
        case wrongFile
    }

    private static let header = Data("ZAPITCH".utf8) + [1]
    private static let info = Data("zapitch-backup-1".utf8)
    private static let saltBytes = 16
    private static let nonceBytes = 12
    private static let tagBytes = 16

    static func seal(_ text: String, code: String) -> Data {
        seal(text, code: code, salt: random(saltBytes), nonce: random(nonceBytes))
    }

    /// The salt and nonce must be new for every file; only a test gives its own.
    static func seal(_ text: String, code: String, salt: Data, nonce: Data) -> Data {
        let bound = header + salt
        // Neither can fail: the nonce and key have the sizes AES-GCM asks for.
        let box = try! AES.GCM.seal(
            Data(text.utf8), using: key(code, salt: salt), nonce: AES.GCM.Nonce(data: nonce), authenticating: bound)
        return bound + nonce + box.ciphertext + box.tag
    }

    static func open(_ file: Data, code: String) throws(Failure) -> String {
        // Indices from 0, whatever the file was cut from.
        let file = Data(file)
        let bound = header.count + saltBytes
        guard file.count >= bound + nonceBytes + tagBytes, file.starts(with: header) else { throw .wrongFile }
        guard let box = try? AES.GCM.SealedBox(combined: file[bound...]),
            let text = try? AES.GCM.open(
                box, using: key(code, salt: file[header.count..<bound]), authenticating: file[..<bound])
        else { throw .wrongCode }
        return String(decoding: text, as: UTF8.self)
    }

    private static func key(_ code: String, salt: Data) -> SymmetricKey {
        HKDF<SHA256>.deriveKey(
            inputKeyMaterial: SymmetricKey(data: Data(code.utf8)), salt: salt, info: info, outputByteCount: 32)
    }

    private static func random(_ count: Int) -> Data {
        var generator = SystemRandomNumberGenerator()
        return Data((0..<count).map { _ in UInt8.random(in: .min ... .max, using: &generator) })
    }
}
