import SwiftUI
import ZapitchCore

/// A channel as a card: what's on and how far through it is, or its qualities while the guide doesn't know.
struct StationTile: View {
    let item: StationItem
    let name: String
    let chosen: Bool
    let play: () -> Void
    @State private var pointed = false

    var body: some View {
        Button(action: play) {
            VStack(alignment: .leading, spacing: 6) {
                HStack(alignment: .top) {
                    PlayableLogo(address: item.station.preferred.logoUrl, side: 44, pointed: pointed)
                    Spacer()
                    if item.favorite {
                        Image(systemName: "star.fill").foregroundStyle(.lime).accessibilityLabel("Favorite")
                    }
                }
                Spacer(minLength: 0)
                Text(name).font(.system(size: 15, weight: .semibold))
                Text(item.now?.title ?? item.qualities ?? " ").foregroundStyle(.softChalk)
                if let now = item.now { ProgrammeBar(programme: now) } else { Color.clear.frame(height: 4) }
            }
            .lineLimit(1)
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .frame(height: 138)
            .background(pointed || chosen ? .lightTurf : .turf, in: .rect(cornerRadius: 12))
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .onHover { pointed = $0 }
    }
}
