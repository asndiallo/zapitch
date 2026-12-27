import SwiftUI

/// Back, play or pause, and forward, as in every player. Without [skip] there's nowhere to move to.
struct TransportButtons: View {
    let paused: Bool
    let playOrPause: () -> Void
    let skip: ((_ forward: Bool) -> Void)?

    var body: some View {
        if let skip {
            Button {
                skip(false)
            } label: {
                Label("Back 10 seconds", systemImage: "gobackward.10")
            }
            .help("Back 10 seconds (←)")
        }
        Button(action: playOrPause) {
            Label(paused ? "Play" : "Pause", systemImage: paused ? "play.fill" : "pause.fill").frame(width: 24)
        }
        .help(paused ? "Play (Space)" : "Pause (Space)")
        if let skip {
            Button {
                skip(true)
            } label: {
                Label("Forward 10 seconds", systemImage: "goforward.10")
            }
            .help("Forward 10 seconds (→)")
        }
    }
}
