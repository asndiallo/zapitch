import SwiftUI
import ZapitchCore

/// How far through [programme] is, moving along each minute.
struct ProgrammeBar: View {
    let programme: Programme

    var body: some View {
        TimelineView(.everyMinute) { time in
            let done = programme.fraction(atMillis: Int64(time.date.timeIntervalSince1970 * 1000))
            Capsule()
                .fill(.chalk.opacity(0.25))
                .overlay(alignment: .leading) {
                    GeometryReader { bar in
                        Capsule().fill(.lime).frame(width: bar.size.width * CGFloat(done))
                    }
                }
        }
        .frame(height: 4)
        .accessibilityHidden(true)
    }
}
