import SwiftUI
import ZapitchCore

/// The programme, how much of it is kept, and where playback is. Dragged, it goes back in what's kept.
struct LiveTimeline: View {
    let playback: LivePlayback
    let programme: Programme?
    @Binding var held: Bool
    /// Where it's being dragged to, from 0 to 1. Nothing moves until it's let go of.
    @State private var dragged: Double?

    var body: some View {
        Observing(playback.kept) { (kept: KeptLive?) in
            let now = Int64(Date.now.timeIntervalSince1970 * 1000)
            // There even while nothing is kept: it's only read once something is shown for it.
            HStack(spacing: 12) {
                if let kept, let line = line(now, kept) {
                    Text(time(line.startMillis))
                    track(line, kept, now)
                    Text(time(line.endMillis))
                }
            }
            .font(.small)
            .foregroundStyle(.white)
        }
    }

    private func line(_ now: Int64, _ kept: KeptLive) -> LiveLine? {
        LiveLine.companion.of(
            programmeStart: programme.map { KotlinLong(longLong: $0.startMillis) },
            programmeEnd: programme.map { KotlinLong(longLong: $0.endMillis) }, nowMillis: now, kept: kept)
    }

    private func track(_ line: LiveLine, _ kept: KeptLive, _ now: Int64) -> some View {
        let from = Double(line.from)
        let live = Double(line.live)
        let at = dragged ?? Double(line.position)
        return GeometryReader { space in
            let width = space.size.width
            ZStack(alignment: .leading) {
                Capsule().fill(.white.opacity(0.2)).frame(height: 4)
                Capsule().fill(.white.opacity(0.45)).frame(width: max(live - from, 0) * width, height: 4)
                    .offset(x: from * width)
                Capsule().fill(.lime).frame(width: max(at - from, 0) * width, height: 4).offset(x: from * width)
                Circle().fill(.white).frame(width: 14, height: 14).offset(x: at * width - 7)
            }
            .frame(maxHeight: .infinity)
            .contentShape(.rect)
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { drag in
                        held = true
                        dragged = min(max(drag.location.x / max(width, 1), from), max(live, from))
                    }
                    .onEnded { _ in
                        held = false
                        guard let to = dragged else { return }
                        dragged = nil
                        let watched = line.startMillis + Int64(to * Double(line.endMillis - line.startMillis))
                        playback.seekTo(positionMillis: kept.newestMillis - (now - watched))
                    })
        }
        .frame(height: 20)
        .accessibilityElement()
        .accessibilityLabel("Position")
        .accessibilityValue(kept.isBehind ? Text("\(clock(kept.behindMillis)) behind live") : Text("Live"))
        .accessibilityAdjustableAction { playback.skip(forward: $0 == .increment) }
    }

    private func time(_ millis: Int64) -> String {
        Date(timeIntervalSince1970: Double(millis) / 1000).formatted(date: .omitted, time: .shortened)
    }
}

/// Back to what's on now, with how far that is. Only once someone has gone back.
struct GoLiveButton: View {
    let playback: LivePlayback

    var body: some View {
        Observing(playback.kept) { (kept: KeptLive?) in
            // There even while it's empty, as above.
            HStack(spacing: 10) {
                if let kept, kept.isBehind {
                    Button(action: playback.goLive) { Label("Live", systemImage: "forward.end.alt.fill") }
                        .labelStyle(.titleAndIcon)
                        .help("Back to live (L)")
                    Text("\(clock(kept.behindMillis)) behind live").font(.small).monospacedDigit()
                        .foregroundStyle(.white)
                }
            }
        }
    }
}

/// When live TV is kept to be paused, for the menu bar.
struct LivePausePicker: View {
    @Binding var livePause: LivePause

    var body: some View {
        Picker("Pause Live TV", selection: $livePause) {
            Text("Always Ready").tag(LivePause.always)
            Text("When Paused").tag(LivePause.whenPaused)
            Text("Off").tag(LivePause.off)
        }
    }
}
