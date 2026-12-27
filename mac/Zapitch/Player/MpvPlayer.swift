import AppKit
import Libmpv
import ZapitchCore

/// One libmpv player, drawing into [layer], so at most one provider connection is open. It tells [playback] what
/// happens to the stream, and [recording] what happens to the live channel being kept, which it then plays instead of
/// the provider's. Used from the main thread; mpv's own threads only wake it, and read through [files] or [keptFiles].
@MainActor
final class MpvPlayer: NSObject, @MainActor TitlePlayer, @MainActor LiveStreamPlayer, ObservableObject {
    enum Content {
        /// With a place to keep each channel.
        case live(keep: () -> KeptStream)
        case titles
    }

    private enum Next {
        case stream(StreamLocation, startAtMillis: Int64)
        case record(StreamLocation, recording: Int64)
        /// From what's live when nil.
        case kept(fromMillis: Int64?)
    }

    let layer = MetalLayer()
    private(set) lazy var view = VideoView.LayerView(videoLayer: layer) { [weak self] in self?.resized() }

    /// False from opening a stream until its first picture, so the last channel's isn't shown meanwhile.
    @Published private(set) var showsPicture = false
    weak var playback: (any StreamEvents)?
    weak var recording: (any RecorderEvents)?
    private(set) var tracks = Tracks()
    var onTracks: (() -> Void)?

    private var mpv: OpaquePointer?
    @Published var muted = false { didSet { applyMute() } }
    private let waker = Waker()
    private var defaultUserAgent = ""

    /// The status the provider answered the last stream with while it opened, from mpv's log: libmpv doesn't report
    /// it otherwise.
    private var httpStatus: Int?

    /// How many streams mpv was asked to load and hasn't said have ended, which it does once the connection is closed.
    /// More than one only while it goes from one place in what's kept to another.
    private var loads = 0

    /// From asking mpv to load a stream until it starts on it. Replaced before that, it would never say it ended.
    private var starting = false

    /// mpv was asked to stop, and to load nothing since.
    private var stopping = false

    /// What to open once the stream that's loaded has let go of its connection.
    private var next: Next?

    private let keep: (() -> KeptStream)?
    private var recorder: LiveRecorder?
    private let keptFiles = KeptFiles()

    /// What's loaded is what [recorder] keeps, or kept, and where in it mpv started. Nil for the provider's stream.
    private var keptFrom: Int64?

    /// This stream plays, or has. Until then mpv's clock is the last one's.
    private var clockIsCurrent = false

    /// Where films are read from, or nil for live TV, which mpv reads itself.
    private let files: TitleFiles?

    /// Kept, as a stream can be paused before it's loaded.
    private var paused = false

    private var settle: Task<Void, Never>?
    private var reveal: Task<Void, Never>?

    /// Whether the shape was last given the other way, to have mpv read the layer's size again.
    private var nudged = false

    init(_ content: Content) {
        let options: KeyValuePairs<String, String>
        switch content {
        case .live(let keep):
            self.keep = keep
            files = nil
            options = Self.liveOptions
        case .titles:
            keep = nil
            files = TitleFiles()
            options = Self.titleOptions
        }
        super.init()
        layer.backgroundColor = NSColor.black.cgColor
        layer.framebufferOnly = true
        guard let mpv = mpv_create() else { return }
        self.mpv = mpv
        // Drawn with Metal through MoltenVK, decoded by the Mac's hardware where it can. mpv takes the layer's address.
        var target = Int64(Int(bitPattern: Unmanaged.passUnretained(layer).toOpaque()))
        mpv_set_option(mpv, "wid", MPV_FORMAT_INT64, &target)
        for options in [Self.options, options] {
            for (name, value) in options { mpv_set_option_string(mpv, name, value) }
        }
        mpv_request_log_messages(mpv, "warn")
        guard mpv_initialize(mpv) >= 0 else {
            mpv_terminate_destroy(mpv)
            self.mpv = nil
            return
        }
        defaultUserAgent = string("user-agent") ?? ""
        files?.serve(mpv)
        if keep != nil { keptFiles.serve(mpv) }
        mpv_observe_property(mpv, 0, "paused-for-cache", MPV_FORMAT_FLAG)
        mpv_observe_property(mpv, 0, "track-list", MPV_FORMAT_NONE)
        waker.player = self
        mpv_set_wakeup_callback(mpv, Self.wake, Unmanaged.passUnretained(waker).toOpaque())
    }

    isolated deinit { destroy() }

    /// Lets go of the stream and of mpv. Nothing can be played afterwards.
    func destroy() {
        guard let mpv else { return }
        mpv_set_wakeup_callback(mpv, nil, nil)
        self.mpv = nil
        // mpv waits for what it's reading, so that ends first.
        files?.cancel()
        keptFiles.read(from: nil)
        recorder?.close()
        recorder = nil
        mpv_terminate_destroy(mpv)
    }

    // MARK: TitlePlayer

    var positionMillis: Int64 { millis("time-pos") ?? -1 }

    var durationMillis: Int64 { millis("duration") ?? 0 }

    func seekTo(positionMillis: Int64) {
        command("seek", Self.seconds(positionMillis), "absolute")
    }

    /// mpv stops a stream in the background, so the next one waits: a provider may allow only one connection.
    func open(location: StreamLocation, startAtMillis: Int64) {
        showsPicture = false
        paused = false
        guard mpv != nil else {
            // libmpv didn't start: nothing will ever play, and saying so is better than loading forever. Told once the
            // caller is done asking, as a player tells of a failure.
            Task { [weak self] in self?.playback?.failed(httpStatus: nil, notVideo: false) }
            return
        }
        letGo(for: .stream(location, startAtMillis: startAtMillis))
    }

    func resume() {
        paused = false
        set("pause", "no")
    }

    func pause() {
        paused = true
        set("pause", "yes")
    }

    func stop() {
        next = nil
        showsPicture = false
        letGo()
    }

    // MARK: LiveStreamPlayer

    var kept: KeptLive? {
        guard let kept = recorder?.kept, let from = keptFrom, let oldest = kept.oldestMillis?.int64Value else {
            return nil
        }
        let along = clockIsCurrent ? max(positionMillis, 0) : 0
        return KeptLive(oldestMillis: oldest, positionMillis: from + along, newestMillis: kept.newestMillis)
    }

    func record(location: StreamLocation, recording: Int64) { letGo(for: .record(location, recording: recording)) }

    func playKept(fromMillis: KotlinLong?) {
        let kept = Next.kept(fromMillis: fromMillis?.int64Value)
        if loads > 0, keptFrom != nil {
            // Straight from one place to another, so the picture stays until the next. There's no connection to end.
            next = kept
            if !starting { proceed() }
        } else {
            letGo(for: kept)
        }
    }

    func closeRecorder() {
        guard let recorder else { return }
        self.recorder = nil
        recorder.close()
        playback?.letGo()
    }

    private func startRecorder(_ location: StreamLocation, _ number: Int64) {
        guard let keep, let url = URL(string: location.url) else {
            recording?.notRecordable(recording: number)
            return
        }
        closeRecorder()
        keptFrom = nil
        let request = URLRequest(
            stream: url, userAgent: location.headers.userAgent ?? defaultUserAgent, referrer: location.headers.referrer)
        let recorder = LiveRecorder(keep(), request: request) { [weak self] news in
            switch news {
            case .ready: self?.recording?.keptReady(recording: number)
            case .notRecordable: self?.recording?.notRecordable(recording: number)
            case .failed(let status):
                self?.recording?.recordingFailed(
                    recording: number, httpStatus: status.map { KotlinInt(int: Int32($0)) })
            }
        }
        self.recorder = recorder
        playback?.opening()
        recorder.start()
    }

    private func loadKept(_ fromMillis: Int64?) {
        guard let reader = recorder?.kept.reader(millis: fromMillis.map { KotlinLong(longLong: $0) }) else { return }
        keptFrom = reader.startMillis
        keptFiles.read(from: reader)
        load(KeptFiles.address, startAtMillis: 0)
    }

    // MARK: One stream after the other

    /// Has mpv let go of what's loaded, and opens [next] once its connection is closed.
    private func letGo(for next: Next) {
        self.next = next
        if loads > 0 { letGo() } else { proceed() }
    }

    private func letGo() {
        files?.cancel()
        keptFiles.read(from: nil)
        stopping = true
        command("stop")
    }

    private func proceed() {
        guard let next else { return }
        self.next = nil
        switch next {
        case .stream(let location, let startAtMillis): load(location, startAtMillis)
        case .record(let location, let recording): startRecorder(location, recording)
        case .kept(let fromMillis): loadKept(fromMillis)
        }
    }

    private func load(_ location: StreamLocation, _ startAtMillis: Int64) {
        keptFrom = nil
        playback?.opening()
        set("user-agent", location.headers.userAgent ?? defaultUserAgent)
        set("referrer", location.headers.referrer ?? "")
        let address = files?.address(for: location, userAgent: location.headers.userAgent ?? defaultUserAgent)
        load(address ?? location.url, startAtMillis: startAtMillis)
    }

    private func load(_ address: String, startAtMillis: Int64) {
        httpStatus = nil
        clockIsCurrent = false
        loads += 1
        starting = true
        stopping = false
        // The last video's shape isn't this one's.
        nudged = false
        setAspect()
        set("pause", paused ? "yes" : "no")
        set("start", startAtMillis > 0 ? Self.seconds(startAtMillis) : "none")
        command("loadfile", address, "replace")
    }

    /// The video's place changed size. MPVKit's Metal context reads the size only when mpv sets up the video, which a
    /// new aspect setting makes it do; the one given is the video's own, so nothing else changes. Done once the size has
    /// settled, as during a resize it changes on every frame. A move changes it once, and someone is waiting.
    func resized() {
        settle?.cancel()
        settle = Task { [weak self] in
            try? await Task.sleep(for: .milliseconds(self?.view.covered == true ? 20 : 150))
            guard !Task.isCancelled, let self, self.showsPicture else { return }
            self.nudged.toggle()
            self.setAspect()
        }
    }

    /// The video goes to another place, of another size. It's covered until mpv draws at that size, as meanwhile it draws
    /// at the last one in a corner. mpv says when, but it's never waited for long.
    func moved() {
        guard showsPicture else { return }
        view.covered = true
        reveal?.cancel()
        reveal = Task { [weak self] in
            for _ in 0..<30 {
                try? await Task.sleep(for: .milliseconds(50))
                guard !Task.isCancelled, let self else { return }
                if self.string("osd-width") == String(Int(self.layer.drawableSize.width)) { break }
            }
            // For the first picture of that size.
            try? await Task.sleep(for: .milliseconds(50))
            guard !Task.isCancelled else { return }
            self?.view.covered = false
        }
    }

    // MARK: Picture

    /// How a picture whose shape isn't the window's fills it.
    var picture = PictureFit.whole {
        didSet {
            guard picture != oldValue else { return }
            set("panscan", picture == .fill ? "1" : "0")
            set("keepaspect", picture == .stretch ? "no" : "yes")
            setAspect()
        }
    }

    /// The shape mpv is told the video has: its own, unless one was chosen. Nudged, it's the same shape said another
    /// way, which is enough for mpv to set up the video again.
    private func setAspect() {
        let (plain, again) =
            switch picture {
            case .whole, .fill, .stretch: ("-1", string("video-params/aspect") ?? "-1")
            case .sixteenNine: ("16:9", "1.7779")
            case .fourThree: ("4:3", "1.3334")
            }
        set("video-aspect-override", nudged ? again : plain)
    }

    /// At the output, since mpv's own mute is only heard once the two seconds it has handed over have played.
    private func applyMute() { set("ao-mute", muted ? "yes" : "no") }

    /// For what plays and what's opened after it. mpv keeps the pitch of voices.
    func play(speed: Float) { set("speed", String(speed)) }

    // MARK: Tracks

    /// Plays [track], and starts the next channel in its language.
    func choose(_ track: Track) {
        set(track.kind.property, String(track.id))
        if let language = track.language { set(track.kind.languages, language) }
    }

    func subtitlesOff() { set("sid", "no") }

    // MARK: Events

    /// Reaches the player from mpv's threads, and finds it gone if it went before the events were read.
    private final class Waker: @unchecked Sendable {
        weak var player: MpvPlayer?
    }

    /// Called on one of mpv's threads, never after [destroy], which waits for them.
    private static let wake: @convention(c) (UnsafeMutableRawPointer?) -> Void = { context in
        guard let context else { return }
        let waker = Unmanaged<Waker>.fromOpaque(context).takeUnretainedValue()
        DispatchQueue.main.async {
            MainActor.assumeIsolated { waker.player?.readEvents() }
        }
    }

    private func readEvents() {
        while let mpv, let event = mpv_wait_event(mpv, 0)?.pointee, event.event_id != MPV_EVENT_NONE {
            switch event.event_id {
            case MPV_EVENT_START_FILE:
                starting = false
                // Moved again meanwhile.
                if case .kept = next, keptFrom != nil { proceed() }
            case MPV_EVENT_IDLE:
                // Nothing is loaded, also when one it never started on was stopped, which it doesn't say.
                if stopping, loads > 0 {
                    loads = 0
                    starting = false
                    proceed()
                }
            case MPV_EVENT_PLAYBACK_RESTART:
                // Of the stream before this one, if this one hasn't started.
                if starting { break }
                clockIsCurrent = true
                // An error logged while it opened was overcome.
                httpStatus = nil
                showsPicture = true
                playback?.ready()
            case MPV_EVENT_AUDIO_RECONFIG:
                // Each output starts with its sound on.
                if muted { applyMute() }
            case MPV_EVENT_SEEK:
                if files != nil { playback?.buffering() }
            case MPV_EVENT_END_FILE:
                loads = max(loads - 1, 0)
                // Replaced by another place in what's kept.
                if loads > 0 { break }
                // A refusal of the next stream may be the provider still counting this one.
                if keptFrom == nil { playback?.letGo() }
                if next != nil {
                    // What ended was let go of for this one.
                    proceed()
                } else if keptFrom != nil, recorder == nil {
                    // It ended with its recorder, which has said why.
                    break
                } else if let ended = event.data?.assumingMemoryBound(to: mpv_event_end_file.self).pointee {
                    endFile(ended)
                }
            case MPV_EVENT_PROPERTY_CHANGE:
                if let property = event.data?.assumingMemoryBound(to: mpv_event_property.self).pointee {
                    propertyChanged(property)
                }
            case MPV_EVENT_LOG_MESSAGE:
                if let message = event.data?.assumingMemoryBound(to: mpv_event_log_message.self).pointee,
                    let text = message.text
                {
                    // Only while it opens: one logged once it plays, by a subtitle say, isn't the stream's.
                    if !showsPicture { httpStatus = Self.httpStatus(in: String(cString: text)) ?? httpStatus }
                }
            default:
                break
            }
        }
    }

    private func endFile(_ ended: mpv_event_end_file) {
        switch ended.reason {
        case MPV_END_FILE_REASON_EOF:
            playback?.ended()
        case MPV_END_FILE_REASON_ERROR:
            let httpStatus = files?.refusedWith ?? httpStatus
            let notVideo = ended.error == MPV_ERROR_UNKNOWN_FORMAT.rawValue && httpStatus == nil
            playback?.failed(httpStatus: httpStatus.map { KotlinInt(int: Int32($0)) }, notVideo: notVideo)
        default:
            // Stopped, or replaced by the next stream.
            break
        }
    }

    private func propertyChanged(_ property: mpv_event_property) {
        switch String(cString: property.name) {
        case "paused-for-cache":
            guard property.format == MPV_FORMAT_FLAG,
                let waiting = property.data?.assumingMemoryBound(to: Int32.self).pointee
            else { return }
            if waiting != 0 { playback?.buffering() } else { playback?.ready() }
        case "track-list":
            tracks = readTracks()
            onTracks?()
        default:
            break
        }
    }

    /// The status in FFmpeg's "HTTP error 403 Forbidden". The message also names the address, which is never kept.
    nonisolated static func httpStatus(in message: String) -> Int? {
        guard let found = message.range(of: "HTTP error ") else { return nil }
        let digits = message[found.upperBound...].prefix(3)
        guard digits.count == 3, digits.allSatisfy(\.isASCII), let status = Int(digits) else { return nil }
        return status
    }

    private func readTracks() -> Tracks {
        let count = Int(string("track-list/count") ?? "") ?? 0
        var found = Tracks()
        for index in 0..<count {
            let at = "track-list/\(index)"
            guard let kind = string("\(at)/type").flatMap(Track.Kind.init(rawValue:)),
                let id = Int(string("\(at)/id") ?? "")
            else { continue }
            let track = Track(
                kind: kind, id: id,
                language: string("\(at)/lang"),
                title: string("\(at)/title"),
                channels: Int(string("\(at)/demux-channel-count") ?? ""),
                selected: string("\(at)/selected") == "yes")
            switch kind {
            case .audio: found.audio.append(track)
            case .subtitles: found.subtitles.append(track)
            }
        }
        return found
    }

    // MARK: libmpv

    private func string(_ name: String) -> String? {
        guard let mpv, let value = mpv_get_property_string(mpv, name) else { return nil }
        defer { mpv_free(value) }
        return String(cString: value)
    }

    private func millis(_ name: String) -> Int64? {
        var seconds = 0.0
        guard let mpv, mpv_get_property(mpv, name, MPV_FORMAT_DOUBLE, &seconds) >= 0 else { return nil }
        return Int64(seconds * 1000)
    }

    private static func seconds(_ millis: Int64) -> String { String(Double(millis) / 1000) }

    private func set(_ name: String, _ value: String) {
        guard let mpv else { return }
        mpv_set_property_string(mpv, name, value)
    }

    private func command(_ arguments: String...) {
        guard let mpv else { return }
        var pointers: [UnsafePointer<CChar>?] = arguments.map { UnsafePointer(strdup($0)) }
        pointers.append(nil)
        defer {
            for pointer in pointers { free(UnsafeMutablePointer(mutating: pointer)) }
        }
        mpv_command(mpv, &pointers)
    }

    private static let options: KeyValuePairs<String, String> = [
        "vo": "gpu-next",
        "gpu-api": "vulkan",
        "gpu-context": "moltenvk",
        "hwdec": "videotoolbox",
        // The app draws its own controls and takes its own keys.
        "osc": "no",
        "input-default-bindings": "no",
        "input-vo-keyboard": "no",
        "input-media-keys": "no",
        "load-scripts": "no",
        "ytdl": "no",
        "idle": "yes",
        "keep-open": "no",
        "audio-client-name": "Zapitch",
        // Not Core Audio, mpv's first choice: when it fails to open, mpv 0.41 leaves behind a listener that crashes the
        // app once headphones or a speaker come or go, even long after. So it mustn't be what's tried next either.
        // https://github.com/mpv-player/mpv/issues/18274
        "ao": "avfoundation",
        "subs-fallback": "yes",
        // Simpler scaling, as a TV's player does: it took a third of the graphics memory, 57 MB, and a quarter of the CPU.
        "profile": "fast",
    ]

    private static let liveOptions: KeyValuePairs<String, String> = [
        // Going back reads what a [LiveRecorder] keeps, so nothing behind what plays is, and a few seconds ahead are
        // enough, where mpv's default would keep up to 150 MB of a stream with no end.
        "demuxer-max-back-bytes": "0",
        "demuxer-max-bytes": "32MiB",
    ]

    private static let titleOptions: KeyValuePairs<String, String> = [
        "cache": "yes",
        // A minute or so ahead, to ride out a slow moment, and enough behind to go back 10 seconds without asking again.
        "demuxer-max-bytes": "48MiB",
        "demuxer-max-back-bytes": "16MiB",
    ]
}

/// What a stream offers to listen to and read.
struct Tracks {
    var audio: [Track] = []
    var subtitles: [Track] = []
}

struct Track: Identifiable, Hashable {
    enum Kind: String {
        case audio
        case subtitles = "sub"

        var property: String { self == .audio ? "aid" : "sid" }
        var languages: String { self == .audio ? "alang" : "slang" }
    }

    let kind: Kind
    let id: Int
    let language: String?
    let title: String?
    let channels: Int?
    let selected: Bool
}

/// Works around MoltenVK setting the drawable to 1×1 to finish presenting, which flickers.
/// See https://github.com/mpv-player/mpv/pull/13651.
final class MetalLayer: CAMetalLayer {
    override var drawableSize: CGSize {
        get { super.drawableSize }
        set {
            if newValue.width > 1 && newValue.height > 1 { super.drawableSize = newValue }
        }
    }
}
