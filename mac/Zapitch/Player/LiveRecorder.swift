import Foundation
import ZapitchCore

/// Holds the provider connection for a live channel and gives what arrives to a [KeptStream], which mpv reads. It's told
/// of on the main thread. [close] ends the connection and deletes everything that was kept.
final class LiveRecorder: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    enum News: Sendable {
        case ready
        /// It isn't an MPEG-TS, there's no room, or only mpv can connect to it.
        case notRecordable
        case failed(httpStatus: Int?)
    }

    /// All that recorders do, one thing after the other: a new one starts once the last has deleted what it kept, as
    /// the space that frees is the new one's to count.
    private static let work = DispatchQueue(label: "app.zapitch.timeshift", qos: .userInitiated)
    /// The provider's certificate or answer is one URLSession won't take, and mpv does.
    private static let onlyForMpv: Set<URLError.Code> = [
        .secureConnectionFailed, .serverCertificateUntrusted, .serverCertificateHasBadDate,
        .serverCertificateHasUnknownRoot, .serverCertificateNotYetValid, .badServerResponse, .cannotParseResponse,
        .appTransportSecurityRequiresSecureConnection,
    ]

    let kept: KeptStream
    private let request: URLRequest
    private let tell: @MainActor (News) -> Void
    private let state = NSCondition()
    private var session: URLSession?
    private var connected = false
    private var closed = false
    private var ready = false
    /// Said that it's over, which is said once.
    private var over = false

    init(_ kept: KeptStream, request: URLRequest, tell: @escaping @MainActor (News) -> Void) {
        self.kept = kept
        self.request = request
        self.tell = tell
    }

    func start() { Self.work.async { self.connect() } }

    /// Returns once the connection is closed.
    func close() {
        // First, so mpv stops waiting.
        kept.close()
        state.withLock {
            guard !closed else { return }
            closed = true
            session?.invalidateAndCancel()
            session = nil
            let deadline = Date(timeIntervalSinceNow: 2)
            while connected, state.wait(until: deadline) {}
            Self.work.async { self.kept.delete() }
        }
    }

    private func connect() {
        let roomy = kept.prepare()
        state.withLock {
            guard !closed else { return }
            guard roomy else { return end(.notRecordable) }
            let settings = URLSessionConfiguration.ephemeral
            settings.httpMaximumConnectionsPerHost = 1
            settings.urlCache = nil
            settings.timeoutIntervalForRequest = 20
            let queue = OperationQueue()
            queue.maxConcurrentOperationCount = 1
            queue.underlyingQueue = Self.work
            let session = URLSession(configuration: settings, delegate: self, delegateQueue: queue)
            self.session = session
            connected = true
            session.dataTask(with: request).resume()
        }
    }

    /// With [state] locked.
    private func end(_ news: News) {
        guard !over else { return }
        over = true
        say(news)
    }

    private func say(_ news: News) {
        DispatchQueue.main.async { [weak self] in
            guard let self, !state.withLock({ self.closed }) else { return }
            tell(news)
        }
    }

    // MARK: URLSessionDataDelegate

    func urlSession(
        _ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse,
        completionHandler: @escaping (URLSession.ResponseDisposition) -> Void
    ) {
        let status = (response as? HTTPURLResponse)?.statusCode
        if let status, !(200..<300 ~= status) {
            state.withLock { end(.failed(httpStatus: status)) }
            completionHandler(.cancel)
        } else {
            completionHandler(.allow)
        }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        guard state.withLock({ !closed && !over }) else { return }
        let keeping = data.withUnsafeBytes { bytes in
            bytes.baseAddress.map {
                kept.write(bytes: UnsafeMutableRawPointer(mutating: $0), length: Int32(bytes.count))
            } ?? .waiting
        }
        state.withLock {
            switch keeping {
            case .waiting: break
            case .ready:
                if !ready { say(.ready) }
                ready = true
            case .notRecordable:
                end(.notRecordable)
                dataTask.cancel()
            }
        }
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: (any Error)?) {
        let recognised = kept.finish()
        state.withLock {
            connected = false
            state.broadcast()
            if let error = error as? URLError {
                end(Self.onlyForMpv.contains(error.code) && !ready ? .notRecordable : .failed(httpStatus: nil))
            } else {
                // A live stream that ends has been dropped by the server. A few lines of text are a playlist.
                end(recognised ? .failed(httpStatus: nil) : .notRecordable)
            }
        }
    }
}
