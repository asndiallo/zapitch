import SwiftUI
import ZapitchCore

/// How fast a film or an episode can play, for the player's button and the menu bar.
struct SpeedPicker: View {
    @Binding var speed: Float

    var body: some View {
        Picker("Speed", selection: $speed) {
            ForEach(PlaybackSpeed.shared.choices.map(\.floatValue), id: \.self) { choice in
                name(choice).tag(choice)
            }
        }
    }

    private func name(_ choice: Float) -> Text {
        choice == PlaybackSpeed.shared.NORMAL ? Text("Normal") : Text(times(choice))
    }
}

/// Says the speed itself when it isn't the normal one, so nobody wonders why a film sounds hurried.
struct SpeedMenu: View {
    @Binding var speed: Float

    var body: some View {
        Menu {
            SpeedPicker(speed: $speed).pickerStyle(.inline)
        } label: {
            if speed == PlaybackSpeed.shared.NORMAL {
                Label("Speed", systemImage: "gauge.with.dots.needle.67percent")
            } else {
                Text(times(speed))
            }
        }
        .menuIndicator(.hidden)
        .fixedSize()
        .help("Speed")
        .accessibilityLabel("Speed")
        .accessibilityValue(times(speed))
    }
}

private func times(_ speed: Float) -> String { "\(speed.formatted())×" }
