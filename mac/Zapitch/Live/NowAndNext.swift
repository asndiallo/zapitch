import SwiftUI
import ZapitchCore

/// What's on the channel someone stopped on in the lists, and what comes after.
struct NowAndNext: View {
    let model: ChannelBrowserViewModel
    /// Under the channel that plays on, there's room for less.
    let short: Bool

    var body: some View {
        Observing(model.details) { details in
            // There even while nothing is known: the details are only read once something is shown for them.
            VStack {
                if let details { about(details) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func about(_ details: StationDetails) -> some View {
        let station = details.station
        return VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 10) {
                ChannelLogo(address: station.preferred.logoUrl, side: 28)
                Text(GroupPrefix.shared.remove(name: station.name, group: model.state.value.group)).font(.strong)
            }
            .lineLimit(1)
            if let now = details.guide.now {
                self.now(now)
            } else {
                Text("No information").foregroundStyle(.softChalk)
            }
            VStack(alignment: .leading, spacing: 6) {
                ForEach([details.guide.next, details.guide.later].compactMap(\.self), id: \.startMillis) { programme in
                    HStack(spacing: 14) {
                        Text(programme.starts.formatted(date: .omitted, time: .shortened)).foregroundStyle(.softChalk)
                        Text(programme.title)
                    }
                    .lineLimit(1)
                    .accessibilityElement(children: .combine)
                }
            }
            .padding(.top, 6)
        }
    }

    @ViewBuilder
    private func now(_ programme: Programme) -> some View {
        Text(programme.title).font(.heading).lineLimit(2)
        HStack(spacing: 10) {
            Text(programme.hours).foregroundStyle(.softChalk)
            ProgrammeBar(programme: programme).frame(width: 80)
        }
        if let text = programme.description_, !text.isEmpty {
            Text(text).font(.reading).lineLimit(short ? 4 : 8)
        }
    }
}
