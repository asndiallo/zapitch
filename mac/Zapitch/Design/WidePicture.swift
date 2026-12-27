import SwiftUI

/// An episode's picture or a title's wide one, which turns into Play under the mouse, with how far it was watched.
struct WidePicture: View {
    static let width: CGFloat = 220
    let address: String?
    /// Shown whole while there's no wide picture.
    var poster: String?
    let progress: Float?
    let pointed: Bool
    let marked: Bool

    var body: some View {
        Color.clear
            .frame(width: Self.width, height: Self.width * 9 / 16)
            .overlay {
                RemotePicture(address: address ?? poster, longerSide: Self.width) { picture in
                    if address == nil {
                        picture.scaledToFit().frame(maxWidth: .infinity).background(.turf)
                    } else {
                        picture.scaledToFill()
                    }
                } missing: {
                    Rectangle().fill(.turf)
                }
            }
            .overlay {
                if pointed {
                    Image(systemName: "play.fill").font(.system(size: 30)).foregroundStyle(.lime)
                        .frame(maxWidth: .infinity, maxHeight: .infinity).background(.pitch.opacity(0.6))
                }
            }
            .overlay(alignment: .bottom) {
                if let progress { FractionBar(done: progress).padding(8) }
            }
            .clipShape(.rect(cornerRadius: 10))
            .keyboardMark(marked, cornerRadius: 10)
    }
}
