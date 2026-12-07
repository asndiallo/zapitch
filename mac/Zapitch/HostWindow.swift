import AppKit
import SwiftUI

/// Tells [found] which window it's shown in, as SwiftUI doesn't say.
struct HostWindow: NSViewRepresentable {
    let found: (NSWindow?) -> Void

    func makeNSView(context: Context) -> Reporter {
        Reporter(found: found)
    }

    func updateNSView(_ view: Reporter, context: Context) {}

    final class Reporter: NSView {
        let found: (NSWindow?) -> Void

        init(found: @escaping (NSWindow?) -> Void) {
            self.found = found
            super.init(frame: .zero)
        }

        required init?(coder: NSCoder) { nil }

        override func viewDidMoveToWindow() {
            super.viewDidMoveToWindow()
            found(window)
        }
    }
}
