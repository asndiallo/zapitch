import SwiftUI

/// A channel's logo, or a TV while it loads or when there's none.
struct ChannelLogo: View {
    let address: String?
    let side: CGFloat
    @Environment(\.displayScale) private var scale
    @State private var loaded: (address: String, picture: CGImage)?

    var body: some View {
        Group {
            if let picture {
                Image(decorative: picture, scale: scale).resizable().scaledToFit()
            } else {
                Image(systemName: "tv")
                    .foregroundStyle(.softChalk)
                    .frame(width: side, height: side)
                    .background(.turf)
            }
        }
        .frame(width: side, height: side)
        .clipShape(.rect(cornerRadius: side / 5))
        .accessibilityHidden(true)
        .task(id: address) {
            // Even when it's in memory: another row may have put it there since this one was drawn.
            guard let address, loaded?.address != address else { return }
            if let found = await Pictures.shared.load(address, pixels: pixels) { loaded = (address, found) }
        }
    }

    private var pixels: Int { Int(side * scale) }

    /// Never another channel's, which a reused row may have loaded.
    private var picture: CGImage? {
        guard let address else { return nil }
        if let loaded, loaded.address == address { return loaded.picture }
        return Pictures.shared.ready(address, pixels: pixels)
    }
}
