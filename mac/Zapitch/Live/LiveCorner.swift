import CoreGraphics
import SwiftUI
import ZapitchCore

/// The channel that plays on while someone browses. A click brings it back to full size.
struct LiveCorner: View {
    @ObservedObject var live: LiveWatch
    @ObservedObject var session: LivePlayerSession
    /// The country the lists already show.
    let group: String?
    /// Not where that's said below it.
    let tellsNow: Bool
    @State private var pointed = false

    var body: some View {
        Observing(session.model.state, session.playback.status) { (state: PlayerUiState, status: PlaybackStatus) in
            VStack(spacing: 8) {
                picture(status, failed: state.error != nil)
                about(state)
            }
            .padding(10)
            .background(.sideline, in: .rect(cornerRadius: 14))
            .onHover { pointed = $0 }
        }
        .tellsSystem(of: session)
        .focusedSceneValue(\.corner, CornerActions(grow: live.grow, stop: live.stop))
        .task { await stopOnceIdle() }
    }

    private func picture(_ status: PlaybackStatus, failed: Bool) -> some View {
        ZStack {
            Color.black
            VideoView(player: session.player, moved: {}, doubleClicked: {})
                .opacity(session.showsPicture ? 1 : 0)
            if failed || status is PlaybackStatusFailed {
                Label("This channel stopped", systemImage: "exclamationmark.triangle").font(.small)
            } else if !(status is PlaybackStatusPlaying) {
                ProgressView().tint(.white)
            }
            Button(action: live.grow) {
                ZStack {
                    Color.black.opacity(pointed ? 0.45 : 0.001)
                    if pointed {
                        Image(systemName: "arrow.up.left.and.arrow.down.right").font(
                            .system(size: 22, weight: .semibold))
                    }
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .help("Back to full size (⌘])")
            .accessibilityLabel("Back to full size")
        }
        .foregroundStyle(.white)
        .aspectRatio(16 / 9, contentMode: .fit)
        .clipShape(.rect(cornerRadius: 8))
    }

    private func about(_ state: PlayerUiState) -> some View {
        HStack(spacing: 10) {
            ChannelLogo(address: state.station?.preferred.logoUrl, side: 28)
            VStack(alignment: .leading, spacing: 1) {
                Text(GroupPrefix.shared.remove(name: state.station?.name ?? "", group: group)).font(.strong)
                if tellsNow, let now = state.guide.now { Text(now.title).font(.small).foregroundStyle(.softChalk) }
            }
            .lineLimit(1)
            Spacer(minLength: 0)
            MuteButton(player: session.player)
            Button(action: live.stop) { Label("Stop", systemImage: "xmark") }.help("Stop (⌘.)")
        }
        .labelStyle(.iconOnly)
        .buttonStyle(.borderless)
        .tint(.chalk)
    }

    /// Once nobody has touched the Mac for as long as the setting says. Not only this app: someone may have it in view
    /// while they work in another.
    private func stopOnceIdle() async {
        let settings = session.settings
        while !Task.isCancelled {
            try? await Task.sleep(for: .seconds(10))
            guard !Task.isCancelled else { return }
            let allowed = Double(settings.playback.value.whileBrowsing.minutes) * 60
            if Self.untouchedSeconds >= allowed { return live.stop() }
        }
    }

    private static var untouchedSeconds: Double {
        // Any kind of event, which the constant for it has no name for in Swift.
        guard let any = CGEventType(rawValue: ~0) else { return 0 }
        return CGEventSource.secondsSinceLastEventType(.combinedSessionState, eventType: any)
    }
}

/// The lists of Live TV. Beside them are the channel that plays on and what's on the one someone stopped on. Where
/// there's no room, only what plays shows, over their corner.
struct BesideLists<Lists: View>: View {
    @ObservedObject var live: LiveWatch
    let details: ChannelBrowserViewModel?
    @ViewBuilder let lists: Lists

    private static var roomy: CGFloat { 900 }
    private static var besideWidth: CGFloat { 320 }
    private static var overWidth: CGFloat { 250 }
    /// Its picture, what's under it and the space around.
    private static var overHeight: CGFloat { 210 }

    var body: some View {
        GeometryReader { space in
            let corner = live.isFull ? nil : live.session
            let beside = space.size.width >= Self.roomy
            let group = details?.state.value.group
            HStack(alignment: .top, spacing: 0) {
                lists
                    .environment(\.coveredBelow, corner != nil && !beside ? Self.overHeight : 0)
                    .overlay(alignment: .bottomTrailing) {
                        if let corner, !beside {
                            LiveCorner(live: live, session: corner, group: group, tellsNow: true)
                                .frame(width: Self.overWidth)
                                .shadow(radius: 12)
                                .padding(14)
                        }
                    }
                if beside, corner != nil || details != nil {
                    VStack(spacing: 16) {
                        if let corner {
                            LiveCorner(live: live, session: corner, group: group, tellsNow: details == nil)
                        }
                        if let details {
                            NowAndNext(model: details, short: corner != nil).padding(.horizontal, 10)
                        }
                    }
                    .frame(width: Self.besideWidth)
                    .padding(.top, 12)
                    .padding(.trailing, 20)
                }
            }
        }
    }
}

extension EnvironmentValues {
    /// How much of a list's end is under something, so it can scroll clear of it.
    @Entry var coveredBelow: CGFloat = 0
}
