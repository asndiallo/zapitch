import SwiftUI
import ZapitchCore

/// What every player looks like: the picture, what's wrong with it, and controls that show while the mouse moves.
/// Closing it ends [session].
struct PlayerFrame<Controls: View, Over: View>: View {
    @ObservedObject var session: PlayerSession
    /// Where closing goes.
    let origin: LocalizedStringKey
    let status: PlaybackStatus
    let error: UiError?
    /// The controls stay, as while a film is paused or its seek bar held.
    let holdsControls: Bool
    /// Something is over the picture that Esc closes first, and that may be typed in, so the player's keys are off.
    @Binding var covered: Bool
    let retry: () -> Void
    let close: () -> Void
    @ViewBuilder let controls: (Binding<PictureFit>) -> Controls
    /// Shown whether or not the controls are.
    @ViewBuilder let over: Over

    @State private var controlsShown = true
    @State private var hideControls: Task<Void, Never>?
    @State private var escape: Any?
    @State private var window: NSWindow?
    @State private var floatsOnTop = false
    private static var escapeKey: UInt16 { 53 }

    var body: some View {
        Observing(session.settings.playback) { settings in
            let picture = Binding(get: { settings.picture }, set: { session.settings.choosePicture(picture: $0) })
            ZStack {
                VideoView(player: session.player, moved: showControls) {
                    window?.toggleFullScreen(nil)
                }
                .opacity(session.showsPicture ? 1 : 0)
                .ignoresSafeArea()
                StatusView(status: status, error: error, retry: retry)
                if (controlsShown || holdsControls) && !covered {
                    frame(picture)
                        .transition(.opacity)
                }
                over
            }
            .focusedSceneValue(
                \.player,
                covered
                    ? nil
                    : PlayerActions(
                        leave: leave, floatsOnTop: $floatsOnTop, picture: picture,
                        muted: Binding(get: { session.player.muted }, set: { session.player.muted = $0 }),
                        fullScreen: { window?.toggleFullScreen(nil) })
            )
            .onChange(of: settings.picture, initial: true) { _, picture in session.player.picture = picture }
        }
        .background(.black)
        .background(HostWindow { window = $0 })
        .onChange(of: floatsOnTop) { _, floats in
            window?.level = floats ? .floating : .normal
        }
        .onChange(of: holdsControls) { if !holdsControls { showControls() } }
        .onAppear {
            showControls()
            // Esc isn't a shortcut a menu can take, so it's caught here while the player shows.
            escape = NSEvent.addLocalMonitorForEvents(matching: .keyDown) { event in
                guard event.keyCode == Self.escapeKey else { return event }
                if covered { covered = false } else { leave() }
                return nil
            }
        }
        .onDisappear {
            // Left, or its window closed.
            session.end()
            if let escape { NSEvent.removeMonitor(escape) }
            escape = nil
            // Only while watching: the lists are in an ordinary window.
            window?.level = .normal
        }
    }

    private func frame(_ picture: Binding<PictureFit>) -> some View {
        VStack {
            HStack {
                Button(action: close) { Label(origin, systemImage: "chevron.backward") }
                    .labelStyle(.titleAndIcon)
                    .help("Back (Esc or ⌘[)")
                Spacer()
                Button {
                    window?.toggleFullScreen(nil)
                } label: {
                    Label("Full screen", systemImage: "arrow.up.left.and.arrow.down.right")
                }
                .help("Full screen (F)")
            }
            Spacer()
            controls(picture)
        }
        .padding(20)
        .buttonStyle(.bordered)
        // Over a picture of any color, the accent may not show.
        .tint(.white)
        .labelStyle(.iconOnly)
        .controlSize(.large)
        .background {
            LinearGradient(
                colors: [.black.opacity(0.6), .clear, .clear, .black.opacity(0.7)], startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()
            .allowsHitTesting(false)
        }
    }

    private func showControls() {
        withAnimation(.easeOut(duration: 0.15)) { controlsShown = true }
        hideControls?.cancel()
        hideControls = Task {
            try? await Task.sleep(for: .seconds(3))
            guard !Task.isCancelled else { return }
            withAnimation(.easeIn(duration: 0.3)) { controlsShown = false }
            if !holdsControls { NSCursor.setHiddenUntilMouseMoves(true) }
        }
    }

    /// Out of full screen first, as a Mac does.
    private func leave() {
        if let window, window.styleMask.contains(.fullScreen) {
            window.toggleFullScreen(nil)
        } else {
            close()
        }
    }
}
