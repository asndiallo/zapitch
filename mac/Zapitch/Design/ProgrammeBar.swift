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

extension Programme {
    var starts: Date { Date(timeIntervalSince1970: Double(startMillis) / 1000) }

    /// "8:00 – 9:30 PM", as the Mac writes times.
    var hours: String {
        let ends = Date(timeIntervalSince1970: Double(endMillis) / 1000)
        return (starts..<ends).formatted(date: .omitted, time: .shortened)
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
