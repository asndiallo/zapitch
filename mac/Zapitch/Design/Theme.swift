import SwiftUI
import ZapitchCore

/// The TV app's colors (`Theme.kt`), so Zapitch looks the same everywhere.
extension ShapeStyle where Self == Color {
    /// Behind everything.
    static var pitch: Color { Color(rgb: 0x0E1512) }
    /// Behind the list of places, a step lighter.
    static var sideline: Color { Color(rgb: 0x131C18) }
    /// Text.
    static var chalk: Color { Color(rgb: 0xE4ECE7) }
    /// Text that matters less.
    static var softChalk: Color { Color(rgb: 0xB4C2BA) }
    /// The accent: what's chosen, favorite or under way.
    static var lime: Color { Color(rgb: 0xC6F24E) }
    /// Text and icons on the accent.
    static var deepGreen: Color { Color(rgb: 0x141F00) }
    /// Behind buttons and cards.
    static var turf: Color { Color(rgb: 0x1C2823) }
    /// Behind what's chosen or pointed at.
    static var lightTurf: Color { Color(rgb: 0x2A4034) }
}

extension Color {
    fileprivate init(rgb: UInt32) {
        self.init(
            .sRGB, red: Double(rgb >> 16 & 0xFF) / 255, green: Double(rgb >> 8 & 0xFF) / 255,
            blue: Double(rgb & 0xFF) / 255)
    }

    /// As on the TV.
    init(_ profile: ProfileColor) {
        switch profile {
        case .lime: self = .lime
        case .sky: self.init(rgb: 0x7CC7FF)
        case .coral: self.init(rgb: 0xFF9B85)
        case .violet: self.init(rgb: 0xC9A7FF)
        case .amber: self.init(rgb: 0xFFCB57)
        case .teal: self.init(rgb: 0x5FE0C8)
        }
    }
}

extension View {
    /// Zapitch is dark whatever the system's setting, as on a TV.
    func zapitchTheme() -> some View {
        frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(.pitch)
            .foregroundStyle(.chalk)
            .font(.plain)
            .tint(.lime)
            .preferredColorScheme(.dark)
    }
}

/// The one thing to do on a screen.
struct PrimaryButtonStyle: ButtonStyle {
    @Environment(\.isEnabled) private var enabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.strong)
            .foregroundStyle(.deepGreen)
            .padding(.horizontal, 16)
            .padding(.vertical, 7)
            .background(.lime, in: .capsule)
            .opacity(!enabled ? 0.4 : configuration.isPressed ? 0.8 : 1)
    }
}
