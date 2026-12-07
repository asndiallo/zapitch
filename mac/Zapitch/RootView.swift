import SwiftUI
import ZapitchCore

/// Signing in, choosing a profile or watching, as the shared app state says.
struct RootView: View {
    let container: AppleContainer
    @StateObject private var app: Held<AppViewModel>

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
            case .unlock:
                // The Mac can't set a PIN yet, so a profile here has none. Unlocking comes with profiles.
                ProgressView()
            case .watching(let watching):
                LiveTvView(container: container, profile: watching.profile)
                    .id(watching.profile.id)
            }
        }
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
                    Button(profile.name) { pick(profile) }
                        .controlSize(.large)
                }
            }
        }
        .padding()
    }
}
