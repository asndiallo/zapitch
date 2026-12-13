import Foundation
import Libmpv
import ZapitchCore

/// Gives mpv the film it's asked to play as a [TitleFile], under an address of our own, since mpv's own way to read one
/// needs a second connection. One at a time. mpv calls it from its threads, the app from the main one.
final class TitleFiles: @unchecked Sendable {
    private static let scheme = "zapitch-title"
    private let lock = NSLock()
    /// The last file asked for, until it's cancelled. Made before mpv opens it, so it can be cancelled meanwhile.
    private var current: TitleFile?
    private var status: Int?

    /// What the provider answered the last file with, if that's why it didn't play.
    var refusedWith: Int? { lock.withLock { status } }

    /// Called once, and [player] is destroyed before this is let go of.
    func serve(_ player: OpaquePointer) {
        mpv_stream_cb_add_ro(player, Self.scheme, Unmanaged.passUnretained(self).toOpaque(), Self.open)
    }

    /// What mpv is to play [location] by, or nil when it should read it itself: a playlist is many small files.
    func address(for location: StreamLocation, userAgent: String) -> String? {
        guard let url = URL(string: location.url), ["http", "https"].contains(url.scheme?.lowercased()),
            url.pathExtension.lowercased() != "m3u8"
        else {
            replace(with: nil)
            return nil
        }
        replace(with: TitleFile(url: url, userAgent: userAgent, referrer: location.headers.referrer))
        return "\(Self.scheme)://film"
    }

    /// Ends what mpv is waiting for, so it can stop at once.
    func cancel() { replace(with: nil) }

    private func replace(with file: TitleFile?) {
        let last = lock.withLock {
            defer { current = file }
            status = nil
            return current
        }
        last?.cancel()
    }

    private func opened() -> TitleFile? {
        guard let file = lock.withLock({ current }) else { return nil }
        do throws(TitleFile.Refusal) {
            try file.open()
            return file
        } catch {
            lock.withLock { if current === file { status = error.httpStatus } }
            file.close()
            return nil
        }
    }

    // MARK: Called by mpv

    private static let open: mpv_stream_cb_open_ro_fn = { files, _, info in
        guard let files, let info,
            let file = Unmanaged<TitleFiles>.fromOpaque(files).takeUnretainedValue().opened()
        else { return Int32(MPV_ERROR_LOADING_FAILED.rawValue) }
        // Held until mpv closes it.
        info.pointee.cookie = Unmanaged.passRetained(file).toOpaque()
        info.pointee.read_fn = { cookie, target, count in
            guard let target, let file = TitleFiles.file(cookie) else { return -1 }
            return file.read(into: target, count: Int(clamping: count)).map(Int64.init) ?? -1
        }
        info.pointee.seek_fn = { cookie, offset in
            guard let file = TitleFiles.file(cookie), file.seek(to: Int(offset)) else {
                return Int64(MPV_ERROR_GENERIC.rawValue)
            }
            return offset
        }
        info.pointee.size_fn = { cookie in
            TitleFiles.file(cookie)?.length.map(Int64.init) ?? Int64(MPV_ERROR_UNSUPPORTED.rawValue)
        }
        info.pointee.cancel_fn = { cookie in TitleFiles.file(cookie)?.cancel() }
        info.pointee.close_fn = { cookie in
            guard let cookie else { return }
            Unmanaged<TitleFile>.fromOpaque(cookie).takeRetainedValue().close()
        }
        return 0
    }

    private static func file(_ cookie: UnsafeMutableRawPointer?) -> TitleFile? {
        cookie.map { Unmanaged<TitleFile>.fromOpaque($0).takeUnretainedValue() }
    }
}
