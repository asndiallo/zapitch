import SwiftUI

/// The wide picture behind the top of a screen, faded where the text is. One taller than wide is a poster that the
/// provider put there, and isn't shown.
struct Backdrop: View {
    /// The largest picture the app holds, so no sharper than it needs to be: 8 MB.
    private static let pixels = 1920
    private static let height: CGFloat = 460
    let address: String?
    @State private var loaded: (address: String, picture: CGImage)?

    var body: some View {
        ZStack {
            // Never the last one's, behind the text of the next.
            if let loaded, loaded.address == address {
                Color.clear
                    .overlay { Image(decorative: loaded.picture, scale: 1).resizable().scaledToFill() }
                    .clipped()
                    .overlay {
                        LinearGradient(
                            colors: [.pitch, .pitch.opacity(0.75), .pitch.opacity(0.15)], startPoint: .leading,
                            endPoint: .trailing)
                    }
                    .overlay {
                        LinearGradient(colors: [.clear, .clear, .pitch], startPoint: .top, endPoint: .bottom)
                    }
                    .transition(.opacity)
            }
        }
        .frame(height: Self.height)
        .animation(.default, value: address)
        .accessibilityHidden(true)
        .task(id: address) {
            guard let address, let found = await Pictures.shared.load(address, pixels: Self.pixels),
                !Task.isCancelled, found.width > found.height
            else { return }
            withAnimation { loaded = (address, found) }
        }
    }
}
