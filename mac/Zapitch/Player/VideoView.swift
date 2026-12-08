import AppKit
import SwiftUI

/// Shows what [player] draws, at the screen's resolution. It tells [moved] when the mouse moves over it, and
/// [doubleClicked] when it's double-clicked.
struct VideoView: NSViewRepresentable {
    let player: MpvPlayer
    let moved: () -> Void
    let doubleClicked: () -> Void

    func makeNSView(context: Context) -> LayerView {
        LayerView(videoLayer: player.layer)
    }

    func updateNSView(_ view: LayerView, context: Context) {
        view.moved = moved
        view.doubleClicked = doubleClicked
    }

    final class LayerView: NSView {
        private let videoLayer: MetalLayer
        var moved: () -> Void = {}
        var doubleClicked: () -> Void = {}

        init(videoLayer: MetalLayer) {
            self.videoLayer = videoLayer
            super.init(frame: .zero)
            layer = videoLayer
            wantsLayer = true
            addTrackingArea(
                NSTrackingArea(
                    rect: .zero, options: [.mouseMoved, .mouseEnteredAndExited, .activeInKeyWindow, .inVisibleRect],
                    owner: self))
        }

        @available(*, unavailable)
        required init?(coder: NSCoder) { fatalError("Not made from a nib") }

        override func mouseMoved(with event: NSEvent) { moved() }

        override func mouseEntered(with event: NSEvent) { moved() }

        override func mouseDown(with event: NSEvent) {
            if event.clickCount == 2 { doubleClicked() } else { moved() }
        }

        override func layout() {
            super.layout()
            fit()
        }

        override func viewDidChangeBackingProperties() {
            super.viewDidChangeBackingProperties()
            fit()
        }

        private func fit() {
            let scale = window?.backingScaleFactor ?? 2
            videoLayer.contentsScale = scale
            videoLayer.frame = bounds
            videoLayer.drawableSize = CGSize(width: bounds.width * scale, height: bounds.height * scale)
        }
    }
}
