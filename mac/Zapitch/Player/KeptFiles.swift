import Foundation
import Libmpv
import ZapitchCore

/// Gives mpv what a [KeptStream] keeps, under an address of our own. Each jump is a new reader, from one place to the
/// end. mpv calls it from its threads, the app from the main one.
final class KeptFiles: @unchecked Sendable {
    private static let scheme = "zapitch-live"
    static let address = "\(scheme)://kept"
    private let lock = NSLock()
    private var current: (any KeptReader)?

    /// Called once, and [player] is destroyed before this is let go of.
    func serve(_ player: OpaquePointer) {
        mpv_stream_cb_add_ro(player, Self.scheme, Unmanaged.passUnretained(self).toOpaque(), Self.open)
    }

    /// What mpv reads when it next opens [address]. Ends what it waits for in the last one.
    func read(from reader: (any KeptReader)?) {
        let last = lock.withLock {
            defer { current = reader }
            return current
        }
        last?.cancel()
    }

    // MARK: Called by mpv

    /// mpv holds a class, and the reader is a Kotlin interface.
    private final class Reading {
        let reader: any KeptReader
        init(_ reader: any KeptReader) { self.reader = reader }
    }

    private static let open: mpv_stream_cb_open_ro_fn = { files, _, info in
        guard let files, let info else { return Int32(MPV_ERROR_LOADING_FAILED.rawValue) }
        let kept = Unmanaged<KeptFiles>.fromOpaque(files).takeUnretainedValue()
        guard let reader = kept.lock.withLock({ kept.current }) else { return Int32(MPV_ERROR_LOADING_FAILED.rawValue) }
        info.pointee.cookie = Unmanaged.passRetained(Reading(reader)).toOpaque()
        info.pointee.read_fn = { cookie, target, count in
            guard let target, let reader = KeptFiles.reader(cookie) else { return -1 }
            return Int64(reader.read(target: target, count: Int32(clamping: count)))
        }
        info.pointee.cancel_fn = { cookie in KeptFiles.reader(cookie)?.cancel() }
        info.pointee.close_fn = { cookie in
            guard let cookie else { return }
            Unmanaged<Reading>.fromOpaque(cookie).takeRetainedValue().reader.close()
        }
        return 0
    }

    private static func reader(_ cookie: UnsafeMutableRawPointer?) -> (any KeptReader)? {
        cookie.map { Unmanaged<Reading>.fromOpaque($0).takeUnretainedValue().reader }
    }
}
