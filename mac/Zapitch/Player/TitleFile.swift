import Foundation

/// Reads a film or an episode for mpv over one connection at a time. FFmpeg, which mpv would use, asks for another
/// part of a file before it closes the connection to the last, and a provider that allows one refuses it: moving
/// through a film would fail, and one with its index at the end wouldn't start.
///
/// mpv's threads wait in here, so nothing may call it from the main one but [cancel].
final class TitleFile: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    /// What the provider refused the file with.
    struct Refusal: Error {
        let httpStatus: Int?
    }

    private static let megabyte = 1 << 20
    /// All that's held, however long the film. mpv keeps its own besides, so only enough to keep the connection busy.
    private static let capacity = 6 * megabyte
    /// Behind it, as files jump back a little between sound and picture.
    private static let keptBehind = megabyte
    /// Reading on to a place this near is quicker than asking for it.
    private static let readOn = megabyte
    private static let patience = Duration.seconds(30)
    /// After a drop, and the first few also after a refusal, when the provider may still count our last connection.
    private static let waits: [Duration] = [.milliseconds(300), .milliseconds(700), .milliseconds(1500), .seconds(3)]

    private let request: URLRequest
    private let state = NSCondition()
    private var session: URLSession?
    private var task: URLSessionDataTask?
    /// One that was let go of and hasn't said yet that it's closed.
    private var closing: URLSessionTask?

    /// Holds the file from [start] to [end], each byte at its place in the file modulo [capacity]. One block for the
    /// whole film: making room by copying left hundreds of megabytes of freed blocks behind.
    private let buffer = UnsafeMutableRawPointer.allocate(byteCount: capacity, alignment: 1)
    private var start = 0
    private var end = 0
    /// Where mpv reads next.
    private var position = 0
    private var size: Int?
    private var answered = false
    private var finished = false
    private var status: Int?
    private var cancelled = false
    private(set) var seekable = false

    init(url: URL, userAgent: String, referrer: String?) {
        var request = URLRequest(url: url)
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        if let referrer { request.setValue(referrer, forHTTPHeaderField: "Referer") }
        // Ranges are of the file as it is.
        request.setValue("identity", forHTTPHeaderField: "Accept-Encoding")
        self.request = request
        super.init()
    }

    deinit { buffer.deallocate() }

    /// Made only once it's opened, since it holds on to this until [close].
    private func startSession() {
        let settings = URLSessionConfiguration.ephemeral
        settings.httpMaximumConnectionsPerHost = 1
        settings.urlCache = nil
        settings.timeoutIntervalForRequest = 20
        // A film can be paused for hours. A connection dropped meanwhile is made again.
        settings.timeoutIntervalForResource = 24 * 60 * 60
        let queue = OperationQueue()
        queue.maxConcurrentOperationCount = 1
        session = URLSession(configuration: settings, delegate: self, delegateQueue: queue)
    }

    var length: Int? { state.withLock { size } }

    /// Connects, so a refusal is known before mpv looks at the file.
    func open() throws(Refusal) {
        state.lock()
        defer { state.unlock() }
        guard !cancelled else { throw Refusal(httpStatus: nil) }
        startSession()
        guard connected() else { throw Refusal(httpStatus: status) }
    }

    /// At most [count] bytes into [target]: 0 at the end, nil when no more can be had.
    func read(into target: UnsafeMutableRawPointer, count: Int) -> Int? {
        state.lock()
        defer { state.unlock() }
        while true {
            if cancelled { return nil }
            if let size, position >= size { return 0 }
            if position >= start, position < end {
                let from = position % Self.capacity
                // Up to where the block starts over; the rest is read next.
                let taken = min(count, end - position, Self.capacity - from)
                target.copyMemory(from: buffer + from, byteCount: taken)
                position += taken
                state.broadcast()
                return taken
            }
            // All of a file whose length was never said.
            if finished, size == nil, status.map({ 200..<300 ~= $0 }) == true { return 0 }
            guard connected() else { return nil }
            if position >= end, !finished { _ = state.wait(until: Date(timeIntervalSinceNow: 1)) }
        }
    }

    /// Nothing is asked for until it's read there: mpv often moves twice.
    func seek(to target: Int) -> Bool {
        state.withLock {
            guard !cancelled, target >= 0, target == position || seekable else { return false }
            position = target
            state.broadcast()
            return true
        }
    }

    /// Frees whoever waits. Nothing can be read afterwards.
    func cancel() {
        state.withLock {
            cancelled = true
            state.broadcast()
        }
    }

    /// Returns once the connection is closed.
    func close() {
        cancel()
        state.withLock { disconnect() }
        session?.invalidateAndCancel()
        session = nil
    }

    // MARK: The connection. All of it with [state] locked.

    /// Whether a connection brings what's at [position], made again if needed.
    private func connected() -> Bool {
        for wait in [.zero] + Self.waits {
            if wait > .zero { pause(for: wait) }
            if cancelled { return false }
            if isUnderWay { return true }
            disconnect()
            connect()
            let deadline = Date(timeIntervalSinceNow: Double(Self.patience.components.seconds))
            while !answered, !finished, !cancelled, state.wait(until: deadline) {}
            if isUnderWay { return true }
            // What isn't there, or isn't ours, won't be a moment later. A refusal may only be about the last connection.
            if let status, 400..<500 ~= status, ![403, 408, 429, 458].contains(status) { return false }
        }
        return false
    }

    /// Answered well, and either still bringing the file from around [position] or done with all of it.
    private var isUnderWay: Bool {
        guard task != nil, answered, let status, 200..<300 ~= status else { return false }
        guard position >= start, position <= end + Self.readOn else { return false }
        // It was dropped, unless what's wanted came before that.
        return !finished || position < end || size == nil || end == size
    }

    private func connect() {
        start = position
        end = position
        answered = false
        finished = false
        status = nil
        var request = request
        request.setValue("bytes=\(position)-", forHTTPHeaderField: "Range")
        task = session?.dataTask(with: request)
        task?.resume()
    }

    private func disconnect() {
        guard let last = task else { return }
        // First, so what it still brings is dropped, and it isn't held up.
        task = nil
        guard !finished else { return }
        closing = last
        state.broadcast()
        last.cancel()
        let deadline = Date(timeIntervalSinceNow: 2)
        while closing === last, state.wait(until: deadline) {}
        closing = nil
    }

    private func pause(for wait: Duration) {
        let deadline = Date(timeIntervalSinceNow: wait / .seconds(1))
        while !cancelled, state.wait(until: deadline) {}
    }

    /// Puts what there's room for of [bytes] after the rest, and says how many that was.
    private func keep(_ bytes: UnsafeRawBufferPointer) -> Int {
        if position > end {
            // Skipped on the way to where it's read.
            let skipped = min(bytes.count, position - end)
            end += skipped
            start = end
            return skipped
        }
        let needed = max(start, position - Self.keptBehind)
        let at = end % Self.capacity
        let kept = min(bytes.count, Self.capacity - (end - needed), Self.capacity - at)
        guard kept > 0, let from = bytes.baseAddress else { return 0 }
        (buffer + at).copyMemory(from: from, byteCount: kept)
        end += kept
        start = max(start, end - Self.capacity)
        return kept
    }

    // MARK: URLSessionDataDelegate

    func urlSession(
        _ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse,
        completionHandler: @escaping (URLSession.ResponseDisposition) -> Void
    ) {
        state.withLock {
            guard dataTask === task, let answer = response as? HTTPURLResponse else {
                return completionHandler(.cancel)
            }
            answered = true
            status = answer.statusCode
            let range = answer.value(forHTTPHeaderField: "Content-Range")
            if answer.statusCode == 206 {
                seekable = true
                size = range?.split(separator: "/").last.flatMap { Int($0) } ?? size
            } else if answer.statusCode == 200 {
                // The whole file, whatever was asked for.
                start = 0
                end = 0
                seekable = answer.value(forHTTPHeaderField: "Accept-Ranges") == "bytes"
                if answer.expectedContentLength > 0 { size = Int(answer.expectedContentLength) }
            }
            state.broadcast()
            completionHandler(200..<300 ~= answer.statusCode ? .allow : .cancel)
        }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        state.withLock {
            data.withUnsafeBytes { bytes in
                var done = 0
                while done < bytes.count, dataTask === task, !cancelled {
                    let kept = keep(UnsafeRawBufferPointer(rebasing: bytes[done...]))
                    done += kept
                    // Full. Nothing more is taken from the connection until this returns, so the provider waits too.
                    // Suspending the task instead would let the rest of the film pile up in memory every so often.
                    if kept > 0 { state.broadcast() } else { state.wait() }
                }
            }
        }
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: (any Error)?) {
        state.withLock {
            if task === closing { closing = nil }
            if task === self.task { finished = true }
            state.broadcast()
        }
    }
}
