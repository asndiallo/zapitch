import SwiftUI
import ZapitchCore

/// How far through [programme] is, moving along each minute.
struct ProgrammeBar: View {
    let programme: Programme

    var body: some View {
        TimelineView(.everyMinute) { time in
            FractionBar(done: programme.fraction(atMillis: Int64(time.date.timeIntervalSince1970 * 1000)))
        }
    }
}

/// How much is done of something, from 0 to 1.
struct FractionBar: View {
    let done: Float

    var body: some View {
        Capsule()
            .fill(.chalk.opacity(0.25))
            .overlay(alignment: .leading) {
                GeometryReader { bar in
                    Capsule().fill(.lime).frame(width: bar.size.width * CGFloat(min(max(done, 0), 1)))
                }
            }
            .frame(height: 4)
            .accessibilityHidden(true)
    }
}
