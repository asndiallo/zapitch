import SwiftUI

/// A channel's logo, or a TV while it loads or when there's none.
struct ChannelLogo: View {
    let address: String?
    let side: CGFloat

    var body: some View {
        RemotePicture(address: address, longerSide: side) { picture in
            picture.scaledToFit()
        } missing: {
            Image(systemName: "tv")
                .foregroundStyle(.softChalk)
                .frame(width: side, height: side)
                .background(.turf)
        }
        .frame(width: side, height: side)
        .clipShape(.rect(cornerRadius: side / 5))
    }
}
