import CryptoKit
import SwiftUI
import ZapitchCore

/// Backs this Mac up by itself into a folder the person chose, which can be in iCloud Drive. What's synced from a TV is
/// here too, so it's in them. Only while Zapitch is open, and only when something changed.
@MainActor
final class AutomaticBackups: ObservableObject {
    enum Every: Double, CaseIterable, Identifiable {
        case hour = 3600
        case day = 86_400
        case week = 604_800
        var id: Self { self }
    }

    enum Problem {
        /// Deleted, renamed, on a disk that isn't connected, or macOS wasn't allowed to open it.
        case folder
        /// The Keychain wouldn't give the recovery code, and another would open none of the earlier files.
        case code
        case failed
    }

    /// Nil while they're off.
    @Published private(set) var folder: URL?
    @Published private(set) var last: Date?
    @Published private(set) var problem: Problem?
    @Published private(set) var isRunning = false
    @Published private(set) var code: String?
    @Published var every: Every {
        didSet {
            defaults.set(every.rawValue, forKey: Key.every)
            Task { await makeIfDue() }
        }
    }

    /// It never changes, and any thread may ask it.
    nonisolated(unsafe) private let backups: AppleBackups
    private let defaults = UserDefaults.standard
    private var checking: Task<Void, Never>?
    private static let checkedEvery = Duration.seconds(300)

    private enum Key {
        static let folder = "backupFolder"
        static let every = "backupEvery"
        static let last = "backupLast"
        static let digest = "backupDigest"
    }

    init(_ backups: AppleBackups) {
        self.backups = backups
        folder = defaults.string(forKey: Key.folder).map { URL(filePath: $0, directoryHint: .isDirectory) }
        last = defaults.object(forKey: Key.last) as? Date
        every = Every(rawValue: defaults.double(forKey: Key.every)) ?? .hour
        checking = Task { [weak self] in
            await self?.readCode()
            while !Task.isCancelled {
                await self?.makeIfDue()
                try? await Task.sleep(for: Self.checkedEvery)
            }
        }
    }

    /// Starts them, or moves them. The earlier files stay where they are.
    func use(_ folder: URL) async {
        if code == nil { await readCode() }
        if code == nil {
            let made = RecoveryCode.shared.make { KotlinInt(int: .random(in: 0..<$0.int32Value)) }
            do {
                try await backups.keep(code: made)
                code = made
            } catch {
                problem = .code
                return
            }
        }
        self.folder = folder
        defaults.set(folder.path(percentEncoded: false), forKey: Key.folder)
        // There's nothing in the new folder yet, whether or not anything changed.
        defaults.removeObject(forKey: Key.digest)
        await make()
    }

    /// The files and their code stay, for restoring and for turning them on again.
    func turnOff() {
        folder = nil
        problem = nil
        defaults.removeObject(forKey: Key.folder)
    }

    private func readCode() async {
        code = (try? await backups.code()) ?? nil
    }

    private func makeIfDue() async {
        let lastMillis = last.map { KotlinLong(value: Int64($0.timeIntervalSince1970 * 1000)) }
        let now = Int64(Date.now.timeIntervalSince1970 * 1000)
        // After a problem, at every check, so it goes by itself once a disk is connected again.
        guard problem != nil || backups.isDue(last: lastMillis, every: Int64(every.rawValue * 1000), now: now) else {
            return
        }
        await make()
    }

    func make() async {
        guard let folder, !isRunning else { return }
        guard let code else {
            problem = .code
            return
        }
        isRunning = true
        defer { isRunning = false }
        do {
            let content = try await backups.content()
            // As when the last profile was just removed.
            guard !content.isEmpty else { return }
            let text = content.text
            let digest = Data(SHA256.hash(data: Data((code + text).utf8))).base64EncodedString()
            let now = Date.now
            // It never changes, and any thread may use it.
            nonisolated(unsafe) let shelf = backups.shelf(device: Host.current().localizedName ?? "Mac")
            if defaults.string(forKey: Key.digest) != digest {
                try await Self.write(text, code: code, to: folder, shelf: shelf, at: now)
                defaults.set(digest, forKey: Key.digest)
            } else if !Self.exists(folder) {
                throw CocoaError(.fileNoSuchFile)
            }
            last = now
            defaults.set(now, forKey: Key.last)
            problem = nil
        } catch {
            problem = Self.exists(folder) ? .failed : .folder
        }
    }

    private nonisolated static func exists(_ folder: URL) -> Bool {
        // Listed rather than only looked for, as macOS can refuse to open a folder that's there.
        (try? FileManager.default.contentsOfDirectory(atPath: folder.path(percentEncoded: false))) != nil
    }

    /// Away from the window, as the folder can be on a slow disk. Old files go only once the new one is known to open.
    private nonisolated static func write(
        _ text: String, code: String, to folder: URL, shelf: BackupShelf, at now: Date
    ) async throws {
        let millis = Int64(now.timeIntervalSince1970 * 1000)
        let file = folder.appending(path: shelf.fileName(madeAtMillis: millis))
        try BackupFile.seal(text, code: code).write(to: file, options: .atomic)
        guard try BackupFile.open(Data(contentsOf: file), code: code) == text else {
            throw CocoaError(.fileWriteUnknown)
        }
        let names = try FileManager.default.contentsOfDirectory(atPath: folder.path(percentEncoded: false))
        for old in shelf.toDelete(files: names, nowMillis: millis) {
            // One that can't be deleted now is tried again after the next backup.
            try? FileManager.default.removeItem(at: folder.appending(path: old))
        }
    }
}
