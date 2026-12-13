import SwiftUI
import ZapitchCore

/// A channel: its logo, what's on and how far through it is, its qualities, and whether it's a favorite.
struct StationRow: View {
    let item: StationItem
    let name: String
    let chosen: Bool
    /// The list's: a narrow one leaves out how far the programme is, then the qualities, before the name.
    let width: CGFloat
    let play: () -> Void
    let toggleFavorite: () -> Void
    @State private var pointed = false

    var body: some View {
        HStack(spacing: 12) {
            Button(action: play) {
                HStack(spacing: 14) {
                    PlayableLogo(address: item.station.preferred.logoUrl, side: 44, pointed: pointed)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(name).font(.system(size: 15, weight: .semibold))
                        if let now = item.now {
                            Text(now.title).foregroundStyle(.softChalk)
                        }
                    }
                    .lineLimit(1)
                    Spacer(minLength: 0)
                    if width > 560 { progress }
                    if width > 400 { qualities }
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            Button(action: toggleFavorite) {
                Image(systemName: item.favorite ? "star.fill" : "star")
                    .foregroundStyle(item.favorite ? .lime : .softChalk)
                    .frame(width: 32, height: 32)
                    .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .help(item.favoriteAction)
            .accessibilityLabel(Text(item.favoriteAction))
        }
        .padding(.horizontal, 12)
        .frame(height: 60)
        .background(pointed || chosen ? .lightTurf : .clear, in: .rect(cornerRadius: 10))
        .onHover { pointed = $0 }
        .accessibilityElement(children: .contain)
    }

    private var progress: some View {
        Group {
            if let now = item.now { ProgrammeBar(programme: now) } else { Color.clear }
        }
        .frame(width: 110)
    }

    private var qualities: some View {
        HStack(spacing: 10) {
            if item.station.recorded(playing: nil) != nil {
                Image(systemName: "clock.arrow.circlepath").accessibilityLabel("Has recordings")
            }
            if let qualities = item.qualities { Text(qualities).lineLimit(1) }
        }
        .font(.system(size: 13, weight: .semibold))
        .foregroundStyle(.softChalk)
        .frame(width: 140, alignment: .trailing)
    }
}

/// A logo that turns into Play under the mouse.
struct PlayableLogo: View {
    let address: String?
    let side: CGFloat
    let pointed: Bool

    var body: some View {
        ChannelLogo(address: address, side: side)
            .overlay {
                if pointed {
                    Image(systemName: "play.fill")
                        .font(.system(size: side * 0.42))
                        .foregroundStyle(.lime)
                        .frame(width: side, height: side)
                        .background(.pitch.opacity(0.72), in: .rect(cornerRadius: side / 5))
                }
            }
    }
}
