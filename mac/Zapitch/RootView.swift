import SwiftUI
import ZapitchCore

/// Signing in, choosing a profile or watching, as the shared app state says.
struct RootView: View {
    let container: AppleContainer
    @StateObject private var app: Held<AppViewModel>
    /// Leaving a kids profile needs its PIN.
    @State private var gate = LockGate()
    @State private var asked: Question?

    private struct Question: Identifiable {
        let profile: Profile
        var id: String { "\(profile.id)" }
    }

    init(container: AppleContainer) {
        self.container = container
        _app = StateObject(wrappedValue: Held(container.app()))
    }

    var body: some View {
        Observing(app.model.state) { state in
            switch onEnum(of: state) {
            case .loading:
                ProgressView()
            case .firstRun:
                SignInView(container: container)
            case .pickProfile(let pick):
                ProfilePicker(profiles: pick.profiles) { app.model.select(profile: $0.id) }
            case .unlock(let unlock):
                PinView(
                    container.unlock(profile: unlock.profile),
                    unlocked: { app.model.unlocked(profile: unlock.profile.id) },
                    cancel: unlock.canCancel ? { app.model.cancelUnlock() } : nil
                )
                .id(unlock.profile.id)
            case .watching(let watching):
                ShellView(
                    container: container, profile: watching.profile,
                    switchProfile: watching.canSwitch
                        ? {
                            gate.run(action: LockedActionLeave(profile: watching.profile)) { app.model.switchProfile() }
                        }
                        : nil
                )
                .id(watching.profile.id)
                .sheet(item: $asked) { question in
                    PinView(container.unlock(profile: question.profile), unlocked: gate.unlocked, cancel: gate.cancel)
                        .frame(width: 420, height: 380)
                        .zapitchTheme()
                }
                .task {
                    for await profile in gate.asking { asked = profile.map(Question.init) }
                }
            }
        }
        .zapitchTheme()
        // Once SwiftUI has centered the window, which it does after it's shown.
        .background(
            HostWindow { window in
                DispatchQueue.main.async { window.map(WindowPlace.keep) }
            })
    }
}

private struct ProfilePicker: View {
    let profiles: [Profile]
    let pick: (Profile) -> Void

    var body: some View {
        VStack(spacing: 24) {
            Text("Who's watching?").font(.largeTitle)
            HStack(spacing: 16) {
                ForEach(profiles, id: \.id) { profile in
                    Button {
                        pick(profile)
                    } label: {
                        VStack(spacing: 10) {
                            ProfileBadge(profile: profile, side: 72)
                            Text(profile.name).font(.title3)
                        }
                        .padding(16)
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding()
    }
}
