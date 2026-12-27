import AppKit
import SwiftUI

/// Shows what [player] draws, at the screen's resolution. It tells [moved] when the mouse moves over it, and
/// [doubleClicked] when it's double-clicked. The player has one picture, which goes to the place that showed it last.
struct VideoView: NSViewRepresentable {
    let player: MpvPlayer
    let moved: () -> Void
    let doubleClicked: () -> Void

    func makeNSView(context: Context) -> NSView {
        let place = NSView()
        let picture = player.view
        picture.frame = place.bounds
        picture.autoresizingMask = [.width, .height]
        if picture.superview != nil { player.moved() }
        place.addSubview(picture)
        return place
    }

    func updateNSView(_ place: NSView, context: Context) {
        // One on its way out no longer has it.
        guard player.view.superview === place else { return }
        player.view.moved = moved
        player.view.doubleClicked = doubleClicked
    }

    final class LayerView: NSView {
        private let videoLayer: MetalLayer
        private let resized: () -> Void
        /// Covers the picture. Made transparent instead, the layer would hold up what mpv draws next.
        private let cover = CALayer()
        var covered = false {
            didSet {
                CATransaction.begin()
                CATransaction.setDisableActions(true)
                cover.isHidden = !covered
                CATransaction.commit()
            }
        }
        var moved: () -> Void = {}
        var doubleClicked: () -> Void = {}

        init(videoLayer: MetalLayer, resized: @escaping () -> Void) {
            self.videoLayer = videoLayer
            self.resized = resized
            super.init(frame: .zero)
            layer = videoLayer
            wantsLayer = true
            cover.backgroundColor = .black
            cover.isHidden = true
            videoLayer.addSublayer(cover)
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

        // A view with no subviews isn't laid out again when it's resized, as for full screen.
        override func setFrameSize(_ newSize: NSSize) {
            super.setFrameSize(newSize)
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
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            cover.frame = bounds
            CATransaction.commit()
            let size = CGSize(width: bounds.width * scale, height: bounds.height * scale)
            // It has none for a moment while it moves from one place to another.
            guard size != videoLayer.drawableSize, size.width > 1, size.height > 1 else { return }
            videoLayer.drawableSize = size
            resized()
        }
    }
}
