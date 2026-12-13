import SwiftUI

/// The picture at [address], decoded no larger than [longerSide] points, or [missing] while it loads or when there's none.
struct RemotePicture<Shown: View, Missing: View>: View {
    let address: String?
    let longerSide: CGFloat
    @ViewBuilder let shown: (Image) -> Shown
    @ViewBuilder let missing: Missing
    @Environment(\.displayScale) private var scale
    @State private var loaded: (address: String, picture: CGImage)?

    var body: some View {
        Group {
            if let picture {
                shown(Image(decorative: picture, scale: scale).resizable())
            } else {
                missing
            }
        }
        .accessibilityHidden(true)
        .task(id: address) {
            // Even when it's in memory: another row may have put it there since this one was drawn.
            guard let address, loaded?.address != address else { return }
            if let found = await Pictures.shared.load(address, pixels: pixels) { loaded = (address, found) }
        }
    }

    private var pixels: Int { Int(longerSide * scale) }

    /// Never another item's, which a reused row may have loaded.
    private var picture: CGImage? {
        guard let address else { return nil }
        if let loaded, loaded.address == address { return loaded.picture }
        return Pictures.shared.ready(address, pixels: pixels)
    }
}
