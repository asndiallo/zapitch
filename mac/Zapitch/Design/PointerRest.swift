import CoreGraphics
import SwiftUI

extension View {
    /// Once the mouse stays here: on its way somewhere it passes over others.
    func onPointerRest(perform: @escaping () -> Void) -> some View { modifier(PointerRest(rested: perform)) }
}

private struct PointerRest: ViewModifier {
    let rested: () -> Void
    @State private var resting: Task<Void, Never>?

    func body(content: Content) -> some View {
        content.onHover { over in
            resting?.cancel()
            guard over, Self.justMoved else { return }
            resting = Task {
                try? await Task.sleep(for: .milliseconds(250))
                if !Task.isCancelled { rested() }
            }
        }
    }

    /// The arrow keys scroll a list under a mouse nobody touches, and what they're on matters then.
    private static var justMoved: Bool {
        [CGEventType.mouseMoved, .scrollWheel].contains {
            CGEventSource.secondsSinceLastEventType(.combinedSessionState, eventType: $0) < 0.5
        }
    }
}
